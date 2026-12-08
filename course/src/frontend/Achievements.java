package frontend;

import backend.*;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

// Достижения. Список достижений, счётчики прогресса и всплывающее уведомление «Достижение получено».
// Прогресс хранится в файле .fox_and_geese_achievements.txt в домашней папке пользователя
// (строки вида «apples=7» — счётчики и «u=apples10» — получено), поэтому при следующем запуске
// игры достижения продолжаются с того же места. Все методы статические: вызывать можно откуда угодно.
//
// Как добавить своё достижение: добавить строку в static-блок ниже (add(...)), а в нужном месте игры
// вызвать Achievements.add("ключ", 1) (счётчик), Achievements.addBit("ключ", номер) (набор разных
// предметов: считаются разные номера) или Achievements.setMax("ключ", значение) (рекорд).
public class Achievements {
    // Одно достижение.
    public static class Def {
        public final String id;       // уникальное имя
        public final String group;    // раздел на странице достижений
        public final String title;
        public final String desc;
        public final String key;      // какой счётчик смотрим
        public final int target;      // при каком значении счётчика достижение получено
        public final boolean bits;    // true: прогресс = число разных номеров (addBit), иначе обычное число

        Def(String id, String group, String title, String desc, String key, int target, boolean bits) {
            this.id = id;
            this.group = group;
            this.title = title;
            this.desc = desc;
            this.key = key;
            this.target = target;
            this.bits = bits;
        }
    }

    public static final String[] LEVEL_GEN = {"лёгкой", "средней", "сложной"};

    private static final List<Def> ALL = new ArrayList<>();
    private static final Map<String, Integer> counters = new HashMap<>();
    private static final Set<String> unlocked = new HashSet<>();
    private static final File FILE = new File(System.getProperty("user.home"), ".fox_and_geese_achievements.txt");
    private static boolean loaded = false;

    // Уведомления: очередь и то, что показывается сейчас.
    private static final ArrayDeque<Def> pending = new ArrayDeque<>();
    private static Def toast = null;
    private static long toastStart = 0;
    private static final long TOAST_MS = 4600;

    static {
        String g = "Сад";
        def("apples10", g, "Яблочный сбор", "Сорвать 10 яблок", "apples", 10);
        def("apples50", g, "Садовод", "Сорвать 50 яблок", "apples", 50);
        def("flowers10", g, "Букет для лисы", "Сорвать 10 цветов", "flowers", 10);
        def("flowers50", g, "Цветочная фея", "Сорвать 50 цветов", "flowers", 50);
        def("spores1", g, "Грибной чих", "Вызвать споровое облако", "spores", 1);
        def("spores10", g, "Грибник", "Вызвать споровое облако 10 раз", "spores", 10);

        g = "Живность";
        def("butterflies10", g, "Не поймать!", "Спугнуть 10 бабочек", "butterflies", 10);
        def("fireflies10", g, "Ловец светлячков", "Поймать 10 светлячков", "fireflies", 10);
        def("lantern", g, "Фонарщик", "Светить фонариком на вечерней теме 60 секунд", "lantern_sec", 60);

        g = "Зима";
        def("snowman", g, "Снеговик", "Слепить снеговика: щёлкайте по сугробу на зимней теме", "snowman", 1);
        def("snowmen5", g, "Снежная скульптура", "Слепить 5 снеговиков", "snowmen5", 5);
        def("snowman_hi", g, "Вежливый гость", "Поздороваться со снеговиком 5 раз (щёлкнуть по готовому)", "snowman_hi", 5);

        g = "Вечер";
        def("moon1", g, "Лунная качка", "Потрясти луну: щёлкните по ней на вечерней теме", "moon", 1);
        def("moon10", g, "Укачало", "Потрясти луну 10 раз", "moon", 10);
        def("stars5", g, "Звездопад", "Уронить 5 звёзд (обычные бело-голубые)", "stars", 5);
        def("stars25", g, "Желание сбылось", "Уронить 25 звёзд", "stars", 25);
        defBits("const1", g, "Звездочёт", "Найти созвездие: щёлкните по золотой звезде", "const", 1);
        defBits("const2", g, "Звёздная карта", "Найти оба созвездия: лисы и гуся (в каждый запуск игры звёзды рисуют своё)", "const", 2);

        g = "Партии против компьютера";
        String[] sides = {"гусей", "лисы"};
        String[] keys = {"win_g_", "win_f_"};
        for (int s = 0; s < 2; s++) {
            for (int level = 0; level < 3; level++) {
                def(keys[s] + level, g, "Победа " + sides[s] + ": " + LEVEL_GEN[level],
                        "Выиграть за " + (s == 0 ? "гусей" : "лису") + " против компьютера на " + LEVEL_GEN[level] + " сложности",
                        keys[s] + level, 1);
            }
        }
        def("wins10", g, "Победитель", "Выиграть 10 партий против компьютера", "wins", 10);
        def("streak3", g, "Тройная серия", "Выиграть 3 партии подряд", "best_streak", 3);
        def("draw1", g, "Миротворец", "Сыграть вничью с компьютером", "draws", 1);
        def("games25", g, "Ветеран", "Сыграть 25 партий против компьютера", "games", 25);

        g = "Дождь";
        def("umbrella60", g, "Под зонтом", "Продержаться под зонтиком под дождём 60 секунд", "umbrella_sec", 60);
        def("puddles30", g, "Шлёпать по лужам", "Расплескать лужи 30 раз", "puddles", 30);
        def("thunder5", g, "Громовержец", "Вызвать 5 молний щелчком по тучам", "thunder", 5);

        g = "Игра и задачи";
        def("hh1", g, "Игра с другом", "Закончить партию вдвоём с человеком", "hh_games", 1);
        defBits("puzzles5", g, "Решатель", "Решить 5 задач", "puzzles", 5);
        defBits("puzzlesAll", g, "Мастер задач", "Решить все задачи", "puzzles", PuzzleBook.count());
        defBits("themes", g, "Все времена года", "Посмотреть все темы оформления", "themes", Settings.THEME_NAMES.length);
    }

    private static void def(String id, String group, String title, String desc, String key, int target) {
        ALL.add(new Def(id, group, title, desc, key, target, false));
    }

    private static void defBits(String id, String group, String title, String desc, String key, int target) {
        ALL.add(new Def(id, group, title, desc, key, target, true));
    }

    // ---------- Чтение списка и прогресса ----------

    public static List<Def> all() {
        return ALL;
    }

    // Текущее значение прогресса (не больше цели).
    public static int progress(Def d) {
        load();
        int value = counters.getOrDefault(d.key, 0);
        if (d.bits) {
            value = Integer.bitCount(value);
        }
        return Math.min(value, d.target);
    }

    public static boolean isUnlocked(Def d) {
        load();
        return unlocked.contains(d.id);
    }

    public static int unlockedCount() {
        load();
        int n = 0;
        for (Def d : ALL) {
            if (unlocked.contains(d.id)) {
                n++;
            }
        }
        return n;
    }

    // ---------- Изменение прогресса ----------

    // Увеличивает счётчик на n.
    public static void add(String key, int n) {
        load();
        counters.merge(key, n, Integer::sum);
        afterChange(key);
    }

    // Запоминает «предмет» с номером bit (0..30) в наборе key; прогресс = сколько разных предметов.
    public static void addBit(String key, int bit) {
        load();
        int old = counters.getOrDefault(key, 0);
        int now = old | (1 << bit);
        if (now == old) {
            return;
        }
        counters.put(key, now);
        afterChange(key);
    }

    // Рекорд: счётчик становится value, если оно больше прежнего.
    public static void setMax(String key, int value) {
        load();
        if (value > counters.getOrDefault(key, 0)) {
            counters.put(key, value);
            afterChange(key);
        }
    }

    // Просто записывает значение (например, текущую серию побед).
    public static void set(String key, int value) {
        load();
        if (counters.getOrDefault(key, 0) != value) {
            counters.put(key, value);
            afterChange(key);
        }
    }

    // Итог партии против компьютера. kind: Settings.WIN, LOSS или DRAW.
    public static void onGameResult(boolean humanIsGeese, int level, int kind) {
        add("games", 1);
        if (kind == Settings.WIN) {
            add((humanIsGeese ? "win_g_" : "win_f_") + level, 1);
            add("wins", 1);
            load();
            int streak = counters.getOrDefault("streak", 0) + 1;
            set("streak", streak);
            setMax("best_streak", streak);
        } else {
            set("streak", 0);
            if (kind == Settings.DRAW) {
                add("draws", 1);
            }
        }
    }

    // Сбрасывает весь прогресс (пока в игре нет кнопки, оставлено для отладки и будущих настроек).
    public static void resetAll() {
        load();
        counters.clear();
        unlocked.clear();
        save();
    }

    // Проверяем достижения, у которых изменился счётчик.
    private static void afterChange(String key) {
        for (Def d : ALL) {
            if (d.key.equals(key) && !unlocked.contains(d.id) && progress(d) >= d.target) {
                unlocked.add(d.id);
                Sounds.play("achievement");
                synchronized (pending) {
                    pending.add(d);
                }
            }
        }
        save();
    }

    // ---------- Файл ----------

    private static void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        if (!FILE.exists()) {
            return;
        }
        try (BufferedReader reader = new BufferedReader(new FileReader(FILE))) {
            String line;
            while ((line = reader.readLine()) != null) {
                int eq = line.indexOf('=');
                if (eq <= 0) {
                    continue;
                }
                String name = line.substring(0, eq).trim();
                String value = line.substring(eq + 1).trim();
                if (name.equals("u")) {
                    unlocked.add(value);
                } else {
                    try {
                        counters.put(name, Integer.parseInt(value));
                    } catch (NumberFormatException e) {
                        // испорченная строка: пропускаем
                    }
                }
            }
        } catch (IOException e) {
            // не страшно: начнём с нуля
        }
    }

    private static void save() {
        try (FileWriter writer = new FileWriter(FILE)) {
            StringBuilder text = new StringBuilder();
            for (Map.Entry<String, Integer> e : counters.entrySet()) {
                text.append(e.getKey()).append('=').append(e.getValue()).append('\n');
            }
            for (String id : unlocked) {
                text.append("u=").append(id).append('\n');
            }
            writer.write(text.toString());
        } catch (IOException e) {
            // не страшно
        }
    }

    // ---------- Всплывающее уведомление ----------

    // Рисует уведомление «Достижение получено» сверху по центру. width — ширина окна.
    // Вызывается при каждой перерисовке; когда уведомлений нет, ничего не рисует.
    public static void paintToast(Graphics2D g0, int width) {
        long now = System.currentTimeMillis();
        if (toast != null && now - toastStart > TOAST_MS) {
            toast = null;
        }
        if (toast == null) {
            synchronized (pending) {
                toast = pending.poll();
            }
            if (toast == null) {
                return;
            }
            toastStart = now;
        }
        double t = now - toastStart;
        double slide = Math.min(1, t / 350.0);                    // выезжает сверху
        double fade = t > TOAST_MS - 450 ? Math.max(0, (TOAST_MS - t) / 450.0) : 1;
        slide = 1 - Math.pow(1 - slide, 3);

        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        Font head = MenuStyle.font(Font.BOLD, 12);
        Font title = MenuStyle.font(Font.BOLD, 17);
        Font desc = MenuStyle.font(Font.PLAIN, 13);
        int boxW = Math.max(300, Math.min(width - 20, 360));
        int boxH = 74;
        int x = (width - boxW) / 2;
        int y = (int) (-boxH + (boxH + 14) * slide);
        float alpha = (float) fade;
        g.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, alpha));
        g.setColor(new Color(0, 0, 0, 60));
        g.fill(new RoundRectangle2D.Double(x + 2, y + 4, boxW, boxH, 20, 20));
        g.setColor(new Color(0x3B342B));
        g.fill(new RoundRectangle2D.Double(x, y, boxW, boxH, 20, 20));
        g.setColor(new Color(0xF2C14E));
        g.setStroke(new BasicStroke(2f));
        g.draw(new RoundRectangle2D.Double(x + 1, y + 1, boxW - 2, boxH - 2, 20, 20));
        drawMedal(g, x + 12, y + 12, 50, true);
        g.setColor(new Color(0xF2C14E));
        g.setFont(head);
        g.drawString("ДОСТИЖЕНИЕ ПОЛУЧЕНО", x + 72, y + 24);
        g.setColor(Color.WHITE);
        g.setFont(title);
        g.drawString(fit(g, toast.title, boxW - 86), x + 72, y + 44);
        g.setColor(new Color(0xD8D0C0));
        g.setFont(desc);
        g.drawString(fit(g, toast.desc, boxW - 86), x + 72, y + 63);
        g.dispose();
    }

    // Обрезает текст многоточием, чтобы он поместился в ширину w.
    private static String fit(Graphics2D g, String text, int w) {
        FontMetrics fm = g.getFontMetrics();
        if (fm.stringWidth(text) <= w) {
            return text;
        }
        String s = text;
        while (s.length() > 1 && fm.stringWidth(s + "…") > w) {
            s = s.substring(0, s.length() - 1);
        }
        return s + "…";
    }

    // Рисует медаль (кружок с звездой): золотую или серую.
    public static void drawMedal(Graphics2D g0, int x, int y, int size, boolean gold) {
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        Color outer = gold ? new Color(0xE0A82E) : new Color(0xB5ADA0);
        Color inner = gold ? new Color(0xFFD866) : new Color(0xD9D3C7);
        Color star = gold ? new Color(0xFFF6D6) : new Color(0xEFEBE3);
        g.setColor(outer);
        g.fill(new Ellipse2D.Double(x, y, size, size));
        g.setColor(inner);
        g.fill(new Ellipse2D.Double(x + size * 0.08, y + size * 0.08, size * 0.84, size * 0.84));
        g.setColor(star);
        java.awt.geom.Path2D.Double path = new java.awt.geom.Path2D.Double();
        double cx = x + size / 2.0;
        double cy = y + size / 2.0 + size * 0.02;
        for (int i = 0; i < 10; i++) {
            double ang = -Math.PI / 2 + i * Math.PI / 5;
            double r = (i % 2 == 0 ? 0.30 : 0.13) * size;
            double px = cx + Math.cos(ang) * r;
            double py = cy + Math.sin(ang) * r;
            if (i == 0) {
                path.moveTo(px, py);
            } else {
                path.lineTo(px, py);
            }
        }
        path.closePath();
        g.fill(path);
        g.dispose();
    }
}
