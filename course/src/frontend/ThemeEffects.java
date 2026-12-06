package frontend;

import java.awt.AWTEvent;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.event.MouseEvent;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.image.BufferedImage;
import java.util.Random;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

// Живые эффекты поверх фона (у каждой темы свои):
//   День:  яблоки на дереве можно срывать (падают, отскакивают и лежат на траве, потом вырастают снова),
//          цветы на лугу можно срывать, грибы выпускают споры, по дереву можно ударить: посыплются листья,
//          летают бабочки (убегают от курсора).
//   Вечер: всё то же самое, только вместо бабочек светлячки, а фон затемнён: светит «фонарик» у курсора.
//   Зима:  идёт снег (курсор разгоняет снежинки ветром), по деревьям можно ударить: упадёт снег,
//          щелчок по полю выпускает облачко снежинок.
// Фон — квадратная картинка 1000x1000, растянутая на окно (см. BackgroundImage). Поэтому всё, что привязано
// к картинке (яблоки, деревья, цветы), считаем в «координатах фона» (0..1000) и переводим в пиксели окна.
// Эффект рисуется в две стадии: paintBack (сразу после фона, под полем) и paintFront (поверх всего).
// Использование: создать new ThemeEffects(панель, фон), вызывать paintBack/paintFront из рисования панели,
// а щелчки мыши по свободным местам передавать в click(x, y). hit(x, y) говорит, нужна ли «рука».
public class ThemeEffects {
    // ---------- Что есть на картинке (координаты фона, 0..1000) ----------
    // Крупные деревья: {центр x, центр y, радиус x, радиус y} эллипса кроны.
    private static final double[][] CROWNS = {{155, 305, 160, 135}, {850, 295, 140, 115}};
    // Яблоки на левом дереве (нарисованы на самом фоне).
    private static final int[] APPLE_X = {72, 87, 144, 166, 156, 142, 79, 116, 179};
    private static final int[] APPLE_Y = {278, 273, 270, 269, 286, 288, 320, 336, 316};
    private static final double APPLE_R = 9.5;
    // Грибы: {левый, верхний, правый, нижний}.
    private static final int[][] MUSHROOMS = {{225, 905, 275, 950}, {745, 885, 795, 925}};
    // Луг, где растут цветы (по вертикали).
    private static final int MEADOW_TOP = 540;
    private static final int MEADOW_BOTTOM = 940;

    private static final int APPLE_REGROW_MS = 22000;     // через сколько вырастет новое яблоко
    private static final int FLOWER_REGROW_MS = 35000;    // через сколько вырастет новый цветок
    private static final int APPLE_REST_MS = 14000;       // сколько яблоко лежит на траве

    private static final int[] BUTTERFLY_COLORS = {0xF28C28, 0x4FA3E0, 0xE86AA6, 0xF2D13B};
    private static final int[] LEAF_COLORS = {0x5FA84A, 0x7BC258, 0x4E9A45, 0x8CCB5E};

    // Виды частиц.
    private static final int P_SPARK = 0;   // светящаяся точка (искры, лепестки)
    private static final int P_LEAF = 1;    // листок: качается и падает
    private static final int P_SNOW = 2;    // комок снега или снежинка
    private static final int P_SPORE = 3;   // спора гриба: медленно поднимается

    private final JComponent host;
    private final BackgroundImage background;
    private final Random rnd = new Random();
    private final Timer timer = new Timer(25, e -> tick());

    // Размеры окна и положение фона в нём.
    private int w = 0;
    private int h = 0;
    private int ox = 0;
    private int oy = 0;
    private double s = 1;            // во сколько раз фон растянут относительно 1000x1000
    private double uiScale = 1;      // масштаб мелких деталей (бабочки, снежинки)
    private int lastW = 0;
    private int lastH = 0;

    // Тема и картинка.
    private int theme = -1;
    private BufferedImage orig = null;
    private int[] pix = null;        // пиксели исходной картинки
    private int pw = 0;
    private int ph = 0;
    private double k = 1;            // пикселей картинки на единицу координат фона
    private boolean initDone = false;

    private long lastNanos = 0;
    private double time = 0;

    // Мышь (в координатах панели).
    private double mx = -1000;
    private double my = -1000;
    private double pmx = -1000;
    private double pmy = -1000;
    private double mvx = 0;          // скорость мыши, пикселей в секунду
    private double mvy = 0;
    private boolean hasMouse = false;

    // ---------- Яблоки ----------
    private final boolean[] appleGone = new boolean[APPLE_X.length];
    private final long[] appleRegrow = new long[APPLE_X.length];
    private final BufferedImage[] applePatch = new BufferedImage[APPLE_X.length];
    private final int[] applePatchX = new int[APPLE_X.length];
    private final int[] applePatchY = new int[APPLE_X.length];

    private static final int FALL_MAX = 16;
    private final int[] fallState = new int[FALL_MAX];     // 0 нет, 1 падает, 2 лежит
    private final double[] fallX = new double[FALL_MAX];
    private final double[] fallY = new double[FALL_MAX];
    private final double[] fallVx = new double[FALL_MAX];
    private final double[] fallVy = new double[FALL_MAX];
    private final double[] fallGround = new double[FALL_MAX];
    private final double[] fallRot = new double[FALL_MAX];
    private final double[] fallSpin = new double[FALL_MAX];
    private final int[] fallBounces = new int[FALL_MAX];
    private final long[] fallRestStart = new long[FALL_MAX];

    // ---------- Сорванные цветы (заплатки поверх травы) ----------
    private static final int PATCH_MAX = 64;
    private final BufferedImage[] patchImg = new BufferedImage[PATCH_MAX];
    private final int[] patchX = new int[PATCH_MAX];     // положение в пикселях исходной картинки
    private final int[] patchY = new int[PATCH_MAX];
    private final long[] patchBorn = new long[PATCH_MAX];

    // ---------- Частицы ----------
    private static final int PART_MAX = 500;
    private final double[] px = new double[PART_MAX];
    private final double[] py = new double[PART_MAX];
    private final double[] pvx = new double[PART_MAX];
    private final double[] pvy = new double[PART_MAX];
    private final double[] pgrav = new double[PART_MAX];
    private final double[] plife = new double[PART_MAX];
    private final double[] pmax = new double[PART_MAX];
    private final double[] psize = new double[PART_MAX];
    private final double[] prot = new double[PART_MAX];
    private final double[] pspin = new double[PART_MAX];
    private final int[] ptype = new int[PART_MAX];
    private final int[] pcolor = new int[PART_MAX];

    // ---------- Снег ----------
    private static final int SNOW_COUNT = 170;
    private final double[] sx = new double[SNOW_COUNT];
    private final double[] sy = new double[SNOW_COUNT];
    private final double[] sDepth = new double[SNOW_COUNT];   // 0 далеко (мелкая и медленная) ... 1 близко
    private final double[] sPhase = new double[SNOW_COUNT];
    private final double[] sPushX = new double[SNOW_COUNT];   // добавка скорости от ветра мыши
    private final double[] sPushY = new double[SNOW_COUNT];

    // ---------- Бабочки ----------
    private static final int BUTTERFLIES = 5;
    private final double[] bx = new double[BUTTERFLIES];
    private final double[] by = new double[BUTTERFLIES];
    private final double[] bvx = new double[BUTTERFLIES];
    private final double[] bvy = new double[BUTTERFLIES];
    private final double[] btx = new double[BUTTERFLIES];
    private final double[] bty = new double[BUTTERFLIES];
    private final double[] bPhase = new double[BUTTERFLIES];
    private final double[] bNext = new double[BUTTERFLIES];
    private final double[] bFlee = new double[BUTTERFLIES];

    // ---------- Светлячки ----------
    private static final int FIREFLIES = 18;
    private final double[] fx = new double[FIREFLIES];
    private final double[] fy = new double[FIREFLIES];
    private final double[] fvx = new double[FIREFLIES];
    private final double[] fvy = new double[FIREFLIES];
    private final double[] fPhase = new double[FIREFLIES];
    private final double[] fFlash = new double[FIREFLIES];

    private double ambientTimer = 2;

    // panel — компонент, на котором рисуем (его перерисовываем по таймеру).
    public ThemeEffects(JComponent panel, BackgroundImage background) {
        this.host = panel;
        this.background = background;
        // Положение мыши берём из всех событий внутри панели (в том числе над кнопками и карточками).
        Toolkit.getDefaultToolkit().addAWTEventListener(event -> {
            if (event instanceof MouseEvent && event.getSource() instanceof Component) {
                Component source = (Component) event.getSource();
                if (host.isShowing() && SwingUtilities.isDescendingFrom(source, host)) {
                    Point p = SwingUtilities.convertPoint(source, ((MouseEvent) event).getPoint(), host);
                    mx = p.x;
                    my = p.y;
                    hasMouse = true;
                }
            }
        }, AWTEvent.MOUSE_MOTION_EVENT_MASK);
        timer.start();
    }

    // ---------- Время ----------

    // Вызывается таймером: двигает всё и просит панель перерисоваться.
    private void tick() {
        if (!host.isShowing() || host.getWidth() <= 0 || host.getHeight() <= 0) {
            lastNanos = 0;
            return;
        }
        long now = System.nanoTime();
        double dt = lastNanos == 0 ? 0.025 : Math.min(0.06, (now - lastNanos) / 1e9);
        lastNanos = now;
        update(dt);
        host.repaint();
    }

    // Один шаг анимации на dt секунд.
    void update(double dt) {
        setViewport();
        checkTheme();
        if (orig == null || w <= 0) {
            return;
        }
        time += dt;
        if (!initDone) {
            initTheme();
        } else if (w != lastW || h != lastH) {
            rescale();
        }
        lastW = w;
        lastH = h;

        // Скорость мыши (сглаженная).
        if (hasMouse && dt > 0) {
            double nvx = (mx - pmx) / dt;
            double nvy = (my - pmy) / dt;
            if (pmx < -500) {
                nvx = 0;
                nvy = 0;
            }
            mvx = mvx * 0.75 + nvx * 0.25;
            mvy = mvy * 0.75 + nvy * 0.25;
            pmx = mx;
            pmy = my;
        }

        if (theme == Settings.THEME_DAY) {
            updateButterflies(dt);
        } else if (theme == Settings.THEME_EVENING) {
            updateFireflies(dt);
        } else {
            updateSnow(dt);
        }
        updateAmbient(dt);
        updateApples(dt);
        updatePatches();
        updateParticles(dt);
    }

    // Запоминает размеры окна и то, где лежит фон (так же, как рисует BackgroundImage).
    private void setViewport() {
        w = host.getWidth();
        h = host.getHeight();
        int size = Math.max(w, h);
        ox = (w - size) / 2;
        oy = (h - size) / 2;
        s = size / 1000.0;
        uiScale = Math.max(0.7, Math.min(1.5, s));
    }

    // Следит за сменой темы: загружает картинку темы и начинает эффекты с нуля.
    private void checkTheme() {
        int current = Settings.getTheme();
        BufferedImage image = background.getOriginal();
        if (current == theme && image == orig) {
            return;
        }
        theme = current;
        orig = image;
        initDone = false;
        if (orig == null) {
            pix = null;
            return;
        }
        pw = orig.getWidth();
        ph = orig.getHeight();
        k = pw / 1000.0;
        pix = orig.getRGB(0, 0, pw, ph, null, 0, pw);
        for (int i = 0; i < APPLE_X.length; i++) {
            appleGone[i] = false;
            applePatch[i] = null;
        }
        for (int i = 0; i < FALL_MAX; i++) {
            fallState[i] = 0;
        }
        for (int i = 0; i < PATCH_MAX; i++) {
            patchImg[i] = null;
        }
        for (int i = 0; i < PART_MAX; i++) {
            plife[i] = 0;
        }
    }

    // Расставляет снежинки, бабочек и светлячков по окну.
    private void initTheme() {
        initDone = true;
        for (int i = 0; i < SNOW_COUNT; i++) {
            sx[i] = rnd.nextDouble() * w;
            sy[i] = rnd.nextDouble() * h;
            sDepth[i] = Math.pow(rnd.nextDouble(), 1.4);
            sPhase[i] = rnd.nextDouble() * 6.28;
            sPushX[i] = 0;
            sPushY[i] = 0;
        }
        for (int i = 0; i < BUTTERFLIES; i++) {
            bx[i] = rnd.nextDouble() * w;
            by[i] = rnd.nextDouble() * h;
            bvx[i] = 0;
            bvy[i] = -10;
            bPhase[i] = rnd.nextDouble() * 6.28;
            bNext[i] = 0;
            bFlee[i] = 0;
            newButterflyTarget(i);
        }
        for (int i = 0; i < FIREFLIES; i++) {
            fx[i] = rnd.nextDouble() * w;
            fy[i] = h * (0.25 + 0.75 * rnd.nextDouble());
            fvx[i] = (rnd.nextDouble() - 0.5) * 30;
            fvy[i] = (rnd.nextDouble() - 0.5) * 30;
            fPhase[i] = rnd.nextDouble() * 6.28;
            fFlash[i] = 0;
        }
        lastW = w;
        lastH = h;
    }

    // Окно изменило размер: переносим всё на новые места пропорционально.
    private void rescale() {
        if (lastW <= 0 || lastH <= 0) {
            return;
        }
        double kx = (double) w / lastW;
        double ky = (double) h / lastH;
        for (int i = 0; i < SNOW_COUNT; i++) {
            sx[i] *= kx;
            sy[i] *= ky;
        }
        for (int i = 0; i < BUTTERFLIES; i++) {
            bx[i] *= kx;
            by[i] *= ky;
            btx[i] *= kx;
            bty[i] *= ky;
        }
        for (int i = 0; i < FIREFLIES; i++) {
            fx[i] *= kx;
            fy[i] *= ky;
        }
    }

    // ---------- Перевод координат ----------

    private double screenX(double bgX) {
        return ox + bgX * s;
    }

    private double screenY(double bgY) {
        return oy + bgY * s;
    }

    // ---------- Яблоки ----------

    // Яблоко начинает падать из точки (x, y) в координатах фона.
    private void dropApple(double x, double y) {
        int slot = -1;
        for (int i = 0; i < FALL_MAX; i++) {
            if (fallState[i] == 0) {
                slot = i;
                break;
            }
        }
        if (slot < 0) {
            return;
        }
        // Куда упадёт: на луг, но так, чтобы место было видно в окне.
        double visibleTop = -oy / s;
        double visibleBottom = (h - oy) / s;
        double low = Math.max(580, visibleTop + 40);
        double high = Math.min(930, visibleBottom - 40);
        if (high < low + 20) {
            high = low + 20;
        }
        double ground = Math.max(y + 60, low + rnd.nextDouble() * (high - low));
        fallState[slot] = 1;
        fallX[slot] = x;
        fallY[slot] = y;
        fallVx[slot] = (rnd.nextDouble() - 0.5) * 60;
        fallVy[slot] = 0;
        fallGround[slot] = ground;
        fallRot[slot] = rnd.nextDouble() * 6.28;
        fallSpin[slot] = (rnd.nextDouble() - 0.5) * 8;
        fallBounces[slot] = 0;
    }

    // Срывает яблоко с дерева (номер i).
    private void pickApple(int i) {
        appleGone[i] = true;
        appleRegrow[i] = System.currentTimeMillis() + APPLE_REGROW_MS;
        if (applePatch[i] == null) {
            buildApplePatch(i);
        }
        dropApple(APPLE_X[i], APPLE_Y[i]);
        for (int n = 0; n < 3; n++) {
            spawn(P_LEAF, screenX(APPLE_X[i]), screenY(APPLE_Y[i]), (rnd.nextDouble() - 0.5) * 60,
                    -10 + rnd.nextDouble() * 20, 3 + rnd.nextDouble() * 2, 5 * uiScale,
                    LEAF_COLORS[rnd.nextInt(LEAF_COLORS.length)], 70);
        }
    }

    // Двигает падающие яблоки и возвращает яблоки на дерево.
    private void updateApples(double dt) {
        long now = System.currentTimeMillis();
        for (int i = 0; i < APPLE_X.length; i++) {
            if (appleGone[i] && now >= appleRegrow[i]) {
                appleGone[i] = false;
                for (int n = 0; n < 4; n++) {
                    spawn(P_SPARK, screenX(APPLE_X[i]), screenY(APPLE_Y[i]), (rnd.nextDouble() - 0.5) * 60,
                            (rnd.nextDouble() - 0.5) * 60, 0.7, 3 * uiScale, 0xFFE07A, 0);
                }
            }
        }
        for (int i = 0; i < FALL_MAX; i++) {
            if (fallState[i] == 1) {
                fallVy[i] += 2400 * dt;
                fallY[i] += fallVy[i] * dt;
                fallX[i] += fallVx[i] * dt;
                fallRot[i] += fallSpin[i] * dt;
                if (fallY[i] >= fallGround[i]) {
                    fallY[i] = fallGround[i];
                    fallBounces[i]++;
                    fallVy[i] = -fallVy[i] * 0.36;
                    fallVx[i] *= 0.5;
                    fallSpin[i] *= 0.5;
                    if (fallBounces[i] >= 3 || Math.abs(fallVy[i]) < 140) {
                        fallState[i] = 2;
                        fallRestStart[i] = now;
                    }
                }
            } else if (fallState[i] == 2) {
                if (now - fallRestStart[i] > APPLE_REST_MS + 1500) {
                    fallState[i] = 0;
                }
            }
        }
    }

    // ---------- Цветы ----------

    // Трава: зелёный сильнее красного и синего. Всё остальное — лепестки, ягоды, грибы.
    private static boolean isGrass(int rgb) {
        int r = (rgb >> 16) & 255;
        int g = (rgb >> 8) & 255;
        int b = rgb & 255;
        return g > r + 10 && g > b + 15;
    }

    // Красноватый пиксель (яблоко).
    private static boolean isRed(int rgb) {
        int r = (rgb >> 16) & 255;
        int g = (rgb >> 8) & 255;
        int b = rgb & 255;
        return r > g + 55 && r > b + 45;
    }

    // Увеличивает маску на один пиксель во все стороны.
    private static boolean[] dilate(boolean[] mask, int side) {
        boolean[] result = mask.clone();
        for (int y = 0; y < side; y++) {
            for (int x = 0; x < side; x++) {
                if (!mask[y * side + x]) {
                    continue;
                }
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        int nx = x + dx;
                        int ny = y + dy;
                        if (nx >= 0 && ny >= 0 && nx < side && ny < side) {
                            result[ny * side + nx] = true;
                        }
                    }
                }
            }
        }
        return result;
    }

    // Лежит ли пиксель картинки (ix, iy) в уже закрашенном месте.
    private boolean insidePatch(int ix, int iy) {
        for (int i = 0; i < PATCH_MAX; i++) {
            if (patchImg[i] != null && ix >= patchX[i] && iy >= patchY[i]
                    && ix < patchX[i] + patchImg[i].getWidth() && iy < patchY[i] + patchImg[i].getHeight()) {
                return true;
            }
        }
        return false;
    }

    // Пробует сорвать цветок в точке фона (bx, by). Если act = false, только проверяет, есть ли там цветок.
    private boolean pickFlower(double bgX, double bgY, boolean act, int screenPx, int screenPy) {
        if (pix == null || bgY < MEADOW_TOP || bgY > MEADOW_BOTTOM || bgX < 0 || bgX > 1000) {
            return false;
        }
        int cx = (int) (bgX * k);
        int cy = (int) (bgY * k);
        if (cx < 0 || cy < 0 || cx >= pw || cy >= ph) {
            return false;
        }
        int startColor = pix[cy * pw + cx];
        if (isGrass(startColor) || insidePatch(cx, cy)) {
            return false;
        }
        if (!act) {
            return true;
        }

        // Заливка: собираем все «не травяные» пиксели вокруг точки (в пределах круга).
        int radius = (int) Math.ceil(16 * k);
        int side = 2 * radius + 1;
        boolean[] mask = new boolean[side * side];
        int[] queue = new int[side * side];
        int head = 0;
        int tail = 0;
        mask[radius * side + radius] = true;
        queue[tail++] = radius * side + radius;
        while (head < tail) {
            int cur = queue[head++];
            int qx = cur % side;
            int qy = cur / side;
            for (int dy = -1; dy <= 1; dy++) {
                for (int dx = -1; dx <= 1; dx++) {
                    int nx = qx + dx;
                    int ny = qy + dy;
                    if (nx < 0 || ny < 0 || nx >= side || ny >= side || mask[ny * side + nx]) {
                        continue;
                    }
                    if ((nx - radius) * (nx - radius) + (ny - radius) * (ny - radius) > radius * radius) {
                        continue;
                    }
                    int gx = cx - radius + nx;
                    int gy = cy - radius + ny;
                    if (gx < 0 || gy < 0 || gx >= pw || gy >= ph || isGrass(pix[gy * pw + gx])) {
                        continue;
                    }
                    mask[ny * side + nx] = true;
                    queue[tail++] = ny * side + nx;
                }
            }
        }
        if (tail < 6) {
            return false;
        }
        mask = dilate(dilate(mask, side), side);
        makePatch(mask, side, cx - radius, cy - radius, false);
        int rgb = startColor & 0xFFFFFF;
        for (int n = 0; n < 6; n++) {
            spawn(P_SPARK, screenPx, screenPy, (rnd.nextDouble() - 0.5) * 140, -40 - rnd.nextDouble() * 80,
                    0.9 + rnd.nextDouble() * 0.4, 3.5 * uiScale, rgb, 260);
        }
        return true;
    }

    // Делает «заплатку» по маске: закрашивает отмеченные пиксели цветом соседней травы (или листвы).
    // mask — квадрат side x side, его левый верхний угол лежит в пикселе картинки (x0, y0).
    // Возвращает номер ячейки заплатки.
    private int makePatch(boolean[] mask, int side, int x0, int y0, boolean forApple) {
        int minX = side;
        int minY = side;
        int maxX = -1;
        int maxY = -1;
        for (int y = 0; y < side; y++) {
            for (int x = 0; x < side; x++) {
                if (mask[y * side + x]) {
                    minX = Math.min(minX, x);
                    maxX = Math.max(maxX, x);
                    minY = Math.min(minY, y);
                    maxY = Math.max(maxY, y);
                }
            }
        }
        if (maxX < 0) {
            return -1;
        }
        int bw = maxX - minX + 1;
        int bh = maxY - minY + 1;

        // Средний цвет вокруг: смотрим кольцо шириной 8 пикселей около маски.
        int sumR = 0;
        int sumG = 0;
        int sumB = 0;
        int count = 0;
        int pad = 8;
        for (int y = minY - pad; y <= maxY + pad; y++) {
            for (int x = minX - pad; x <= maxX + pad; x++) {
                int gx = x0 + x;
                int gy = y0 + y;
                if (gx < 0 || gy < 0 || gx >= pw || gy >= ph) {
                    continue;
                }
                if (x >= 0 && y >= 0 && x < side && y < side && mask[y * side + x]) {
                    continue;
                }
                int c = pix[gy * pw + gx];
                boolean good = forApple ? !isRed(c) && isGrass(c) : isGrass(c);
                if (good) {
                    sumR += (c >> 16) & 255;
                    sumG += (c >> 8) & 255;
                    sumB += c & 255;
                    count++;
                }
            }
        }
        int baseR = count > 0 ? sumR / count : 129;
        int baseG = count > 0 ? sumG / count : 193;
        int baseB = count > 0 ? sumB / count : 101;

        // Каждую строку заполняем цветом, плавно переходящим от левого соседа к правому:
        // так сохраняются горизонтальные полосы травы и заплатка не видна.
        BufferedImage img = new BufferedImage(bw, bh, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < bh; y++) {
            for (int x = 0; x < bw; x++) {
                int mx0 = minX + x;
                int my0 = minY + y;
                if (!mask[my0 * side + mx0]) {
                    continue;
                }
                int left = -1;
                int leftDist = 0;
                for (int d = 1; d <= 14 && left < 0; d++) {
                    left = cleanPixel(mask, side, x0, y0, mx0 - d, my0, forApple);
                    leftDist = d;
                }
                int right = -1;
                int rightDist = 0;
                for (int d = 1; d <= 14 && right < 0; d++) {
                    right = cleanPixel(mask, side, x0, y0, mx0 + d, my0, forApple);
                    rightDist = d;
                }
                int base = 0xFF000000 | (baseR << 16) | (baseG << 8) | baseB;
                int color;
                if (left >= 0 && right >= 0) {
                    double part = (double) leftDist / (leftDist + rightDist);
                    color = mix(left, right, part);
                } else if (left >= 0) {
                    color = left;
                } else if (right >= 0) {
                    color = right;
                } else {
                    color = base;
                }
                int noise = 0;
                int r = Math.max(0, Math.min(255, ((color >> 16) & 255) + noise));
                int g = Math.max(0, Math.min(255, ((color >> 8) & 255) + noise));
                int b = Math.max(0, Math.min(255, (color & 255) + noise));
                img.setRGB(x, y, 0xFF000000 | (r << 16) | (g << 8) | b);
            }
        }

        if (forApple) {
            lastPatchImage = img;
            lastPatchX = x0 + minX;
            lastPatchY = y0 + minY;
            return 0;
        }
        // Свободная ячейка (если все заняты, заменяем самую старую).
        int slot = 0;
        for (int i = 0; i < PATCH_MAX; i++) {
            if (patchImg[i] == null) {
                slot = i;
                break;
            }
            if (patchBorn[i] < patchBorn[slot]) {
                slot = i;
            }
        }
        patchImg[slot] = img;
        patchX[slot] = x0 + minX;
        patchY[slot] = y0 + minY;
        patchBorn[slot] = System.currentTimeMillis();
        return slot;
    }

    // Цвет «чистого» пикселя картинки рядом с заплаткой или -1, если пиксель в маске или это не трава (не листва).
    // (mx, my) — координаты в маске, (x0, y0) — где маска лежит на картинке.
    private int cleanPixel(boolean[] mask, int side, int x0, int y0, int mx, int my, boolean forApple) {
        if (mx >= 0 && my >= 0 && mx < side && my < side && mask[my * side + mx]) {
            return -1;
        }
        int gx = x0 + mx;
        int gy = y0 + my;
        if (gx < 0 || gy < 0 || gx >= pw || gy >= ph) {
            return -1;
        }
        int c = pix[gy * pw + gx];
        boolean good = forApple ? !isRed(c) && isGrass(c) : isGrass(c);
        return good ? c : -1;
    }

    // Смешивает два цвета: part = 0 даёт a, part = 1 даёт b.
    private static int mix(int a, int b, double part) {
        int r = (int) (((a >> 16) & 255) * (1 - part) + ((b >> 16) & 255) * part);
        int g = (int) (((a >> 8) & 255) * (1 - part) + ((b >> 8) & 255) * part);
        int bl = (int) ((a & 255) * (1 - part) + (b & 255) * part);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    // Результат makePatch для яблок (яблочные заплатки хранятся отдельно).
    private BufferedImage lastPatchImage = null;
    private int lastPatchX = 0;
    private int lastPatchY = 0;

    // Строит заплатку на место яблока i: закрашиваем красные пиксели около яблока цветом листвы.
    // Берём только те пиксели, которые ближе к этому яблоку, чем к соседним (чтобы не «откусить» соседа).
    private void buildApplePatch(int i) {
        int radius = (int) Math.ceil(13 * k);
        int side = 2 * radius + 1;
        int centerX = (int) Math.round(APPLE_X[i] * k);
        int centerY = (int) Math.round(APPLE_Y[i] * k);
        boolean[] mask = new boolean[side * side];
        for (int y = 0; y < side; y++) {
            for (int x = 0; x < side; x++) {
                int gx = centerX - radius + x;
                int gy = centerY - radius + y;
                if (gx < 0 || gy < 0 || gx >= pw || gy >= ph || !isRed(pix[gy * pw + gx])) {
                    continue;
                }
                if (nearestApple(gx, gy) == i) {
                    mask[y * side + x] = true;
                }
            }
        }
        mask = dilate(mask, side);
        for (int y = 0; y < side; y++) {          // после расширения снова оставляем только «свою» часть
            for (int x = 0; x < side; x++) {
                if (mask[y * side + x] && nearestApple(centerX - radius + x, centerY - radius + y) != i) {
                    mask[y * side + x] = false;
                }
            }
        }
        lastPatchImage = null;
        makePatch(mask, side, centerX - radius, centerY - radius, true);
        applePatch[i] = lastPatchImage;
        applePatchX[i] = lastPatchX;
        applePatchY[i] = lastPatchY;
        if (applePatch[i] == null) {
            applePatch[i] = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        }
    }

    // Номер ближайшего яблока к пикселю картинки (gx, gy).
    private int nearestApple(int gx, int gy) {
        int best = 0;
        double bestDist = Double.MAX_VALUE;
        for (int a = 0; a < APPLE_X.length; a++) {
            double dx = gx - APPLE_X[a] * k;
            double dy = gy - APPLE_Y[a] * k;
            double d = dx * dx + dy * dy;
            if (d < bestDist) {
                bestDist = d;
                best = a;
            }
        }
        return best;
    }

    // Убирает заплатки, когда цветы выросли заново.
    private void updatePatches() {
        long now = System.currentTimeMillis();
        for (int i = 0; i < PATCH_MAX; i++) {
            if (patchImg[i] != null && now - patchBorn[i] > FLOWER_REGROW_MS) {
                patchImg[i] = null;
            }
        }
    }

    // ---------- Щелчки ----------

    // Есть ли в этой точке что-то интерактивное (для курсора «рука»).
    public boolean hit(int x, int y) {
        return probe(x, y, false);
    }

    // Щелчок по панели. Возвращает true, если щелчок что-то сделал (тогда игре его передавать не надо).
    public boolean click(int x, int y) {
        return probe(x, y, true);
    }

    // Общий разбор точки. Идём от верхних предметов к нижним.
    private boolean probe(int x, int y, boolean act) {
        setViewport();
        if (orig == null || w <= 0) {
            return false;
        }
        double bgX = (x - ox) / s;
        double bgY = (y - oy) / s;

        if (theme == Settings.THEME_DAY) {
            for (int i = 0; i < BUTTERFLIES; i++) {
                if (Math.hypot(x - bx[i], y - by[i]) < 24 * uiScale) {
                    if (act) {
                        bFlee[i] = 2.2;
                        for (int n = 0; n < 8; n++) {
                            spawn(P_SPARK, bx[i], by[i], (rnd.nextDouble() - 0.5) * 160, (rnd.nextDouble() - 0.5) * 160,
                                    0.8, 3.5 * uiScale, BUTTERFLY_COLORS[n % BUTTERFLY_COLORS.length], 0);
                        }
                    }
                    return true;
                }
            }
        } else if (theme == Settings.THEME_EVENING) {
            for (int i = 0; i < FIREFLIES; i++) {
                if (Math.hypot(x - fx[i], y - fy[i]) < 22 * uiScale) {
                    if (act) {
                        fFlash[i] = 1.0;
                        for (int n = 0; n < 10; n++) {
                            spawn(P_SPARK, fx[i], fy[i], (rnd.nextDouble() - 0.5) * 140, (rnd.nextDouble() - 0.5) * 140,
                                    0.9, 3 * uiScale, 0xEFFF8A, 0);
                        }
                    }
                    return true;
                }
            }
        }

        if (theme != Settings.THEME_WINTER) {
            // Лежащие яблоки: подобрать.
            for (int i = 0; i < FALL_MAX; i++) {
                if (fallState[i] == 2 && Math.hypot(bgX - fallX[i], bgY - fallY[i]) < APPLE_R * 1.8) {
                    if (act) {
                        fallState[i] = 0;
                        for (int n = 0; n < 8; n++) {
                            spawn(P_SPARK, screenX(fallX[i]), screenY(fallY[i]), (rnd.nextDouble() - 0.5) * 180,
                                    -30 - rnd.nextDouble() * 120, 0.8, 3.5 * uiScale, 0xFF6A5A, 300);
                        }
                    }
                    return true;
                }
            }
            // Яблоки на дереве: срываем ближайшее.
            int nearest = -1;
            double nearestDist = 13;
            for (int i = 0; i < APPLE_X.length; i++) {
                double d = Math.hypot(bgX - APPLE_X[i], bgY - APPLE_Y[i]);
                if (!appleGone[i] && d < nearestDist) {
                    nearestDist = d;
                    nearest = i;
                }
            }
            if (nearest >= 0) {
                if (act) {
                    pickApple(nearest);
                }
                return true;
            }
            // Грибы: выпускают споры.
            for (int[] box : MUSHROOMS) {
                if (bgX >= box[0] && bgX <= box[2] && bgY >= box[1] && bgY <= box[3]) {
                    if (act) {
                        for (int n = 0; n < 16; n++) {
                            spawn(P_SPORE, screenX(box[0] + (box[2] - box[0]) * rnd.nextDouble()), screenY(box[1] + 6),
                                    (rnd.nextDouble() - 0.5) * 70, -20 - rnd.nextDouble() * 50, 1.6 + rnd.nextDouble(),
                                    2.5 * uiScale, 0xF4E9C8, 0);
                        }
                    }
                    return true;
                }
            }
            // Цветы.
            if (pickFlower(bgX, bgY, act, x, y)) {
                return true;
            }
        }

        // Кроны больших деревьев: ударить по дереву.
        for (int c = 0; c < CROWNS.length; c++) {
            double ex = (bgX - CROWNS[c][0]) / CROWNS[c][2];
            double ey = (bgY - CROWNS[c][1]) / CROWNS[c][3];
            if (ex * ex + ey * ey <= 1) {
                if (act) {
                    shakeTree(c);
                }
                return true;
            }
        }

        // Зимой щелчок по любому месту выпускает облачко снежинок (но поле от этого не «занято»).
        if (act && theme == Settings.THEME_WINTER) {
            for (int n = 0; n < 26; n++) {
                double angle = rnd.nextDouble() * 6.283;
                double speed = 30 + rnd.nextDouble() * 150;
                spawn(P_SNOW, x, y, Math.cos(angle) * speed, Math.sin(angle) * speed - 40, 1.3 + rnd.nextDouble() * 0.8,
                        (1.5 + rnd.nextDouble() * 2.5) * uiScale, 0xFFFFFF, 60);
            }
        }
        return false;
    }

    // Встряхивает крону: с неё сыплются листья (зимой снег), с левого дерева может упасть яблоко.
    private void shakeTree(int crown) {
        double cx = CROWNS[crown][0];
        double cy = CROWNS[crown][1];
        double rx = CROWNS[crown][2];
        double ry = CROWNS[crown][3];
        int count = theme == Settings.THEME_WINTER ? 26 : 16;
        for (int n = 0; n < count; n++) {
            double angle = rnd.nextDouble() * 6.283;
            double dist = Math.sqrt(rnd.nextDouble());
            double bgPx = cx + Math.cos(angle) * rx * dist;
            double bgPy = cy + Math.sin(angle) * ry * dist * 0.8;
            double sxp = screenX(bgPx);
            double syp = screenY(bgPy);
            if (theme == Settings.THEME_WINTER) {
                spawn(P_SNOW, sxp, syp, (rnd.nextDouble() - 0.5) * 50, rnd.nextDouble() * 30,
                        1.4 + rnd.nextDouble() * 1.0, (2.5 + rnd.nextDouble() * 3.5) * uiScale, 0xFFFFFF, 300);
            } else {
                spawn(P_LEAF, sxp, syp, (rnd.nextDouble() - 0.5) * 80, rnd.nextDouble() * 20,
                        3 + rnd.nextDouble() * 3, (4 + rnd.nextDouble() * 3) * uiScale,
                        LEAF_COLORS[rnd.nextInt(LEAF_COLORS.length)], 70);
            }
        }
        // На левом дереве растут яблоки: иногда одно падает от тряски.
        if (crown == 0 && theme != Settings.THEME_WINTER && rnd.nextDouble() < 0.4) {
            int pick = -1;
            int seen = 0;
            for (int i = 0; i < APPLE_X.length; i++) {
                if (!appleGone[i]) {
                    seen++;
                    if (rnd.nextInt(seen) == 0) {
                        pick = i;
                    }
                }
            }
            if (pick >= 0) {
                pickApple(pick);
            }
        }
    }

    // ---------- Частицы ----------

    // Создаёт частицу. Если все ячейки заняты, пропускаем (лишняя искра не важна).
    private void spawn(int type, double x, double y, double vx, double vy, double life, double size, int color,
                       double gravity) {
        for (int i = 0; i < PART_MAX; i++) {
            if (plife[i] <= 0) {
                px[i] = x;
                py[i] = y;
                pvx[i] = vx;
                pvy[i] = vy;
                plife[i] = life;
                pmax[i] = life;
                psize[i] = size;
                ptype[i] = type;
                pcolor[i] = color;
                pgrav[i] = gravity;
                prot[i] = rnd.nextDouble() * 6.28;
                pspin[i] = (rnd.nextDouble() - 0.5) * 6;
                return;
            }
        }
    }

    private void updateParticles(double dt) {
        for (int i = 0; i < PART_MAX; i++) {
            if (plife[i] <= 0) {
                continue;
            }
            plife[i] -= dt;
            prot[i] += pspin[i] * dt;
            if (ptype[i] == P_LEAF) {
                // Листок: падает до скорости около 60 пикселей в секунду и качается из стороны в сторону.
                pvy[i] += (pgrav[i] - pvy[i] * 1.2) * dt;
                pvx[i] += (Math.sin(time * 2.6 + prot[i] * 3) * 55 - pvx[i]) * Math.min(1, dt * 2.5);
            } else if (ptype[i] == P_SPORE) {
                pvx[i] *= Math.exp(-1.2 * dt);
                pvy[i] += (-14 - pvy[i]) * Math.min(1, dt * 1.2);
            } else {
                pvy[i] += pgrav[i] * dt;
                double drag = Math.exp(-1.6 * dt);
                pvx[i] *= drag;
                if (ptype[i] != P_SNOW) {
                    pvy[i] *= drag;
                }
            }
            px[i] += pvx[i] * dt;
            py[i] += pvy[i] * dt;
        }
    }

    // Изредка роняем листик (или комочек снега) с кроны.
    private void updateAmbient(double dt) {
        ambientTimer -= dt;
        if (ambientTimer > 0) {
            return;
        }
        ambientTimer = 2.5 + rnd.nextDouble() * 3.5;
        int c = rnd.nextInt(CROWNS.length);
        double angle = rnd.nextDouble() * 6.283;
        double dist = Math.sqrt(rnd.nextDouble());
        double sxp = screenX(CROWNS[c][0] + Math.cos(angle) * CROWNS[c][2] * dist);
        double syp = screenY(CROWNS[c][1] + Math.abs(Math.sin(angle)) * CROWNS[c][3] * dist * 0.8);
        if (sxp < 0 || sxp > w || syp < 0 || syp > h) {
            return;
        }
        if (theme == Settings.THEME_WINTER) {
            spawn(P_SNOW, sxp, syp, (rnd.nextDouble() - 0.5) * 20, 10, 2.2, (2 + rnd.nextDouble() * 2) * uiScale,
                    0xFFFFFF, 220);
        } else {
            spawn(P_LEAF, sxp, syp, 0, 0, 7 + rnd.nextDouble() * 3, 5 * uiScale,
                    LEAF_COLORS[rnd.nextInt(LEAF_COLORS.length)], 70);
        }
    }

    // ---------- Снег ----------

    private void updateSnow(double dt) {
        double wind = 12 * Math.sin(time * 0.35) * uiScale;
        double radius = 140 * uiScale;
        for (int i = 0; i < SNOW_COUNT; i++) {
            double depth = sDepth[i];
            double fall = (18 + depth * 55) * uiScale;
            sPhase[i] += dt * (0.6 + depth);
            // Ветер от курсора: снежинки отлетают от него и подхватываются движением мыши.
            if (hasMouse) {
                double dx = sx[i] - mx;
                double dy = sy[i] - my;
                double dist = Math.sqrt(dx * dx + dy * dy);
                if (dist < radius && dist > 0.001) {
                    double power = 1 - dist / radius;
                    sPushX[i] += ((dx / dist) * 420 + mvx * 0.9) * power * dt * (0.6 + depth * 0.8);
                    sPushY[i] += ((dy / dist) * 420 + mvy * 0.9) * power * dt * (0.6 + depth * 0.8);
                }
            }
            double decay = Math.exp(-1.5 * dt);
            sPushX[i] *= decay;
            sPushY[i] *= decay;
            sx[i] += (Math.sin(sPhase[i]) * 14 * uiScale + wind * (0.4 + depth) + sPushX[i]) * dt;
            sy[i] += (fall + sPushY[i]) * dt;
            if (sy[i] > h + 12) {
                sy[i] = -12;
                sx[i] = rnd.nextDouble() * w;
                sPushX[i] = 0;
                sPushY[i] = 0;
            } else if (sy[i] < -60) {
                sy[i] = h + 10;
            }
            if (sx[i] < -30) {
                sx[i] = w + 30;
            } else if (sx[i] > w + 30) {
                sx[i] = -30;
            }
        }
    }

    // ---------- Бабочки ----------

    private void newButterflyTarget(int i) {
        btx[i] = 40 + rnd.nextDouble() * Math.max(1, w - 80);
        bty[i] = 40 + rnd.nextDouble() * Math.max(1, h - 80);
        bNext[i] = time + 3 + rnd.nextDouble() * 4;
    }

    private void updateButterflies(double dt) {
        for (int i = 0; i < BUTTERFLIES; i++) {
            double dx = btx[i] - bx[i];
            double dy = bty[i] - by[i];
            double dist = Math.sqrt(dx * dx + dy * dy);
            if (dist < 30 * uiScale || time > bNext[i]) {
                newButterflyTarget(i);
                dx = btx[i] - bx[i];
                dy = bty[i] - by[i];
                dist = Math.sqrt(dx * dx + dy * dy);
            }
            double speed = (60 + i * 9) * uiScale;
            double dirX = dx / Math.max(1, dist);
            double dirY = dy / Math.max(1, dist);
            // Порхающий путь: добавка поперёк направления.
            double wobble = Math.sin(time * 3 + bPhase[i] * 2) * 45 * uiScale;
            double wantX = dirX * speed - dirY * wobble;
            double wantY = dirY * speed + dirX * wobble;
            // От курсора убегают.
            if (hasMouse) {
                double mdx = bx[i] - mx;
                double mdy = by[i] - my;
                double md = Math.sqrt(mdx * mdx + mdy * mdy);
                double scare = 130 * uiScale;
                if (md < scare && md > 0.001) {
                    double power = 1 - md / scare;
                    wantX += mdx / md * 260 * uiScale * power;
                    wantY += mdy / md * 260 * uiScale * power;
                }
            }
            if (bFlee[i] > 0) {
                bFlee[i] -= dt;
                wantX *= 2.4;
                wantY *= 2.4;
            }
            double blend = Math.min(1, dt * 4);
            bvx[i] += (wantX - bvx[i]) * blend;
            bvy[i] += (wantY - bvy[i]) * blend;
            bx[i] += bvx[i] * dt;
            by[i] += bvy[i] * dt;
            bx[i] = Math.max(-20, Math.min(w + 20, bx[i]));
            by[i] = Math.max(-20, Math.min(h + 20, by[i]));
            double flapSpeed = 15 + Math.hypot(bvx[i], bvy[i]) * 0.05;
            bPhase[i] += dt * flapSpeed;
        }
    }

    // ---------- Светлячки ----------

    private void updateFireflies(double dt) {
        for (int i = 0; i < FIREFLIES; i++) {
            fvx[i] += (rnd.nextDouble() - 0.5) * 220 * dt;
            fvy[i] += (rnd.nextDouble() - 0.5) * 220 * dt;
            // Слегка тянутся к «фонарику».
            if (hasMouse) {
                double dx = mx - fx[i];
                double dy = my - fy[i];
                double dist = Math.sqrt(dx * dx + dy * dy);
                if (dist < 320 * uiScale && dist > 40) {
                    fvx[i] += dx / dist * 22 * dt;
                    fvy[i] += dy / dist * 22 * dt;
                }
            }
            double limit = 48 * uiScale;
            double speed = Math.hypot(fvx[i], fvy[i]);
            if (speed > limit) {
                fvx[i] *= limit / speed;
                fvy[i] *= limit / speed;
            }
            fx[i] += fvx[i] * dt;
            fy[i] += fvy[i] * dt;
            if (fx[i] < 0 || fx[i] > w) {
                fvx[i] = -fvx[i];
                fx[i] = Math.max(0, Math.min(w, fx[i]));
            }
            if (fy[i] < 0 || fy[i] > h) {
                fvy[i] = -fvy[i];
                fy[i] = Math.max(0, Math.min(h, fy[i]));
            }
            fPhase[i] += dt * (1.1 + (i % 4) * 0.35);
            if (fFlash[i] > 0) {
                fFlash[i] -= dt;
            }
        }
    }

    // ---------- Рисование: нижний слой ----------

    // Рисуется сразу после фона (под полем): заплатки на месте сорванного, лежащие яблоки, тьма с фонариком.
    public void paintBack(Graphics2D g0) {
        setViewport();
        checkTheme();
        if (orig == null || w <= 0) {
            return;
        }
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);

        if (theme != Settings.THEME_WINTER) {
            Graphics2D gb = (Graphics2D) g.create();
            gb.translate(ox, oy);
            gb.scale(s, s);          // дальше рисуем в координатах фона
            long now = System.currentTimeMillis();
            double inv = 1.0 / k;
            for (int i = 0; i < APPLE_X.length; i++) {
                if (appleGone[i] && applePatch[i] != null) {
                    gb.drawImage(applePatch[i], new AffineTransform(inv, 0, 0, inv, applePatchX[i] * inv, applePatchY[i] * inv),
                            null);
                }
            }
            for (int i = 0; i < PATCH_MAX; i++) {
                if (patchImg[i] != null) {
                    float fade = (float) Math.min(1, (now - patchBorn[i]) / 120.0);
                    gb.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, fade));
                    gb.drawImage(patchImg[i], new AffineTransform(inv, 0, 0, inv, patchX[i] * inv, patchY[i] * inv), null);
                }
            }
            gb.setComposite(java.awt.AlphaComposite.SrcOver);
            for (int i = 0; i < FALL_MAX; i++) {
                if (fallState[i] != 0) {
                    drawFallenApple(gb, i, now);
                }
            }
            gb.dispose();
        }

        if (theme == Settings.THEME_EVENING) {
            drawFlashlight(g);
        }
        g.dispose();
    }

    // Падающее или лежащее яблоко (рисуем в координатах фона).
    private void drawFallenApple(Graphics2D g, int i, long now) {
        double alpha = 1;
        if (fallState[i] == 2) {
            long rest = now - fallRestStart[i];
            if (rest > APPLE_REST_MS) {
                alpha = Math.max(0, 1 - (rest - APPLE_REST_MS) / 1500.0);
            }
        }
        // Тень на земле: чем ближе яблоко к земле, тем она темнее.
        double near = fallState[i] == 2 ? 1 : Math.max(0, 1 - (fallGround[i] - fallY[i]) / 260.0);
        g.setColor(new Color(0, 0, 0, (int) (70 * near * alpha)));
        g.fill(new Ellipse2D.Double(fallX[i] - APPLE_R * (0.6 + 0.5 * near), fallGround[i] + APPLE_R * 0.55,
                APPLE_R * 2 * (0.6 + 0.5 * near), APPLE_R * 0.7));
        drawApple(g, fallX[i], fallY[i], APPLE_R, fallRot[i], (float) alpha);
    }

    // Рисует яблоко: красный шарик с бликом, черенком и листиком.
    private void drawApple(Graphics2D g0, double cx, double cy, double r, double rot, float alpha) {
        Graphics2D g = (Graphics2D) g0.create();
        g.rotate(rot, cx, cy);
        g.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, alpha));
        double dim = theme == Settings.THEME_EVENING ? 0.72 : 1;
        g.setColor(shade(0xD8322F, dim));
        g.fill(new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r));
        g.setColor(shade(0x9E1F22, dim));
        g.setStroke(new BasicStroke((float) (r * 0.14)));
        g.draw(new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r));
        g.setColor(new Color(255, 255, 255, 120));
        g.fill(new Ellipse2D.Double(cx - r * 0.55, cy - r * 0.6, r * 0.5, r * 0.34));
        g.setColor(shade(0x6B4423, dim));
        g.setStroke(new BasicStroke((float) (r * 0.16), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Double(cx, cy - r * 0.9, cx + r * 0.2, cy - r * 1.4));
        g.setColor(shade(0x5FA84A, dim));
        g.fill(new Ellipse2D.Double(cx + r * 0.25, cy - r * 1.35, r * 0.7, r * 0.38));
        g.dispose();
    }

    private static Color shade(int rgb, double f) {
        int r = (int) (((rgb >> 16) & 255) * f);
        int gr = (int) (((rgb >> 8) & 255) * f);
        int b = (int) ((rgb & 255) * f);
        return new Color(r, gr, b);
    }

    // Вечер: фон затемнён, а вокруг курсора светлое тёплое пятно («фонарик»).
    private void drawFlashlight(Graphics2D g) {
        double cx = hasMouse ? mx : w / 2.0;
        double cy = hasMouse ? my : h / 3.0;
        float r = (float) (Math.max(150, Math.min(340, 0.17 * Math.max(w, h))) * (1 + 0.012 * Math.sin(time * 9)));
        Color warm = new Color(255, 232, 160, 46);
        Color clear = new Color(255, 232, 160, 0);
        Color dark = new Color(4, 8, 26, 155);
        g.setPaint(new RadialGradientPaint((float) cx, (float) cy, r, new float[]{0f, 0.55f, 1f},
                new Color[]{warm, clear, dark}));
        g.fillRect(0, 0, w, h);
    }

    // ---------- Рисование: верхний слой ----------

    // Рисуется поверх всего: снег, бабочки, светлячки и частицы.
    public void paintFront(Graphics2D g0) {
        setViewport();
        if (orig == null || w <= 0 || !initDone) {
            return;
        }
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        if (theme == Settings.THEME_WINTER) {
            drawSnow(g);
        } else if (theme == Settings.THEME_DAY) {
            for (int i = 0; i < BUTTERFLIES; i++) {
                drawButterfly(g, i);
            }
        } else {
            drawFireflies(g);
        }
        drawParticles(g);
        g.dispose();
    }

    private void drawSnow(Graphics2D g) {
        for (int i = 0; i < SNOW_COUNT; i++) {
            double depth = sDepth[i];
            double size = (1.4 + depth * 3.6) * uiScale;
            int alpha = (int) (110 + depth * 125);
            g.setColor(new Color(255, 255, 255, alpha));
            if (size > 3.6 * uiScale) {
                // Крупная снежинка: шесть лучиков.
                g.setStroke(new BasicStroke((float) Math.max(1, size * 0.18), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                double rot = sPhase[i] * 0.3;
                for (int a = 0; a < 3; a++) {
                    double ang = rot + a * Math.PI / 3;
                    double dx = Math.cos(ang) * size * 0.95;
                    double dy = Math.sin(ang) * size * 0.95;
                    g.draw(new Line2D.Double(sx[i] - dx, sy[i] - dy, sx[i] + dx, sy[i] + dy));
                }
            } else {
                g.fill(new Ellipse2D.Double(sx[i] - size / 2, sy[i] - size / 2, size, size));
            }
        }
    }

    private void drawButterfly(Graphics2D g0, int i) {
        Graphics2D g = (Graphics2D) g0.create();
        double sc = uiScale;
        double flap = 0.25 + 0.75 * Math.abs(Math.cos(bPhase[i]));
        double heading = Math.atan2(bvy[i], bvx[i]) + Math.PI / 2;
        g.translate(bx[i], by[i]);
        g.rotate(heading);
        Color wing = new Color(BUTTERFLY_COLORS[i % BUTTERFLY_COLORS.length]);
        Color wingLight = new Color(Math.min(255, wing.getRed() + 60), Math.min(255, wing.getGreen() + 60),
                Math.min(255, wing.getBlue() + 60));
        double big = 12 * sc;
        double small = 8.5 * sc;
        for (int side = -1; side <= 1; side += 2) {
            double width = big * flap;
            double x = side < 0 ? -width : 0;
            g.setColor(wing);
            g.fill(new Ellipse2D.Double(x, -big * 0.95, width, big * 1.05));       // верхнее крыло
            g.setColor(wingLight);
            g.fill(new Ellipse2D.Double(x, 0, small * flap, small));              // нижнее крыло (смещаем ниже)
            g.setColor(new Color(255, 255, 255, 170));
            double dotX = side < 0 ? -width * 0.65 : width * 0.65 - 2.4 * sc;
            g.fill(new Ellipse2D.Double(dotX, -big * 0.6, 2.4 * sc, 2.4 * sc));
        }
        g.setColor(new Color(0x3B2A1E));
        g.fill(new Ellipse2D.Double(-1.5 * sc, -6 * sc, 3 * sc, 12 * sc));
        g.setStroke(new BasicStroke((float) (0.9 * sc)));
        g.draw(new Line2D.Double(-0.5 * sc, -6 * sc, -3 * sc, -10 * sc));
        g.draw(new Line2D.Double(0.5 * sc, -6 * sc, 3 * sc, -10 * sc));
        g.dispose();
    }

    private void drawFireflies(Graphics2D g) {
        for (int i = 0; i < FIREFLIES; i++) {
            double pulse = 0.5 + 0.5 * Math.sin(fPhase[i] * 2.2);
            double glow = 0.25 + 0.75 * pulse;
            double radius = (13 + 9 * pulse) * uiScale;
            if (fFlash[i] > 0) {
                glow = 1;
                radius = (30 + 20 * fFlash[i]) * uiScale;
            }
            g.setPaint(new RadialGradientPaint((float) fx[i], (float) fy[i], (float) radius, new float[]{0f, 1f},
                    new Color[]{new Color(235, 255, 130, (int) (170 * glow)), new Color(235, 255, 130, 0)}));
            g.fill(new Ellipse2D.Double(fx[i] - radius, fy[i] - radius, radius * 2, radius * 2));
            g.setColor(new Color(255, 255, 200, (int) (120 + 135 * glow)));
            double core = 2.6 * uiScale;
            g.fill(new Ellipse2D.Double(fx[i] - core, fy[i] - core, core * 2, core * 2));
        }
    }

    private void drawParticles(Graphics2D g0) {
        for (int i = 0; i < PART_MAX; i++) {
            if (plife[i] <= 0) {
                continue;
            }
            double frac = Math.max(0, Math.min(1, plife[i] / pmax[i]));
            double fade = Math.min(1, frac * 3);           // исчезает в конце жизни
            double size = psize[i];
            int rgb = pcolor[i];
            if (ptype[i] == P_LEAF) {
                Graphics2D g = (Graphics2D) g0.create();
                g.translate(px[i], py[i]);
                g.rotate(prot[i]);
                double dim = theme == Settings.THEME_EVENING ? 0.7 : 1;
                Color c = shade(rgb, dim);
                g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), (int) (255 * fade)));
                g.fill(new Ellipse2D.Double(-size, -size * 0.5, size * 2, size));
                g.setColor(new Color(0, 0, 0, (int) (60 * fade)));
                g.setStroke(new BasicStroke(1f));
                g.draw(new Line2D.Double(-size, 0, size, 0));
                g.dispose();
            } else if (ptype[i] == P_SPARK) {
                double d = size * (0.4 + 0.6 * frac);
                g0.setColor(new Color((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, (int) (255 * fade)));
                g0.fill(new Ellipse2D.Double(px[i] - d, py[i] - d, d * 2, d * 2));
            } else if (ptype[i] == P_SNOW) {
                g0.setColor(new Color(255, 255, 255, (int) (235 * fade)));
                g0.fill(new Ellipse2D.Double(px[i] - size / 2, py[i] - size / 2, size, size));
            } else {
                double d = size * (1.2 - 0.4 * frac);
                g0.setColor(new Color((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, (int) (200 * fade)));
                g0.fill(new Ellipse2D.Double(px[i] - d, py[i] - d, d * 2, d * 2));
            }
        }
    }
}
