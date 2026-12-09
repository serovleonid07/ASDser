package frontend;

import backend.*;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import javax.imageio.ImageIO;

// Картинки фишек (лиса и гусь). Загружает файлы и умеет менять их размер под размер клетки.
// Если картинки не найдены, методы возвращают null, и поле рисует обычные кружки.
public class PieceImages {
    private BufferedImage foxOriginal = load("fox.png");     // исходная картинка лисы (с учётом надетого наряда)
    private BufferedImage gooseOriginal = load("goose.png"); // исходная картинка гуся
    private String foxFile = "fox.png";                      // какой наряд сейчас загружен
    private String gooseFile = "goose.png";

    private BufferedImage foxScaled = null;     // лиса уже нужного размера (кэш)
    private BufferedImage gooseScaled = null;   // гусь уже нужного размера (кэш)
    private int scaledSize = -1;                // для какого размера сделан кэш

    // Открывает файл из папки images для чтения. Сначала ищет в classpath (рядом с классами),
    // потом в папке src/frontend/images (если запускаем из папки проекта). Если файла нет, возвращает null.
    static InputStream openStream(String name) {
        try {
            InputStream stream = PieceImages.class.getResourceAsStream("/images/" + name);
            if (stream != null) {
                return stream;
            }
            String[] folders = {"src/frontend/images/", "course/src/frontend/images/"};
            for (String folder : folders) {
                File file = new File(folder + name);
                if (file.exists()) {
                    return new FileInputStream(file);
                }
            }
        } catch (Exception e) {
            // Не смогли открыть файл: вернём null.
        }
        return null;
    }

    // Загружает картинку из папки images. Если не получилось, возвращает null (тогда рисуем запасной вариант).
    static BufferedImage load(String name) {
        try (InputStream stream = openStream(name)) {
            if (stream != null) {
                return ImageIO.read(stream);
            }
        } catch (Exception e) {
            // Не смогли прочитать файл: вернём null.
        }
        return null;
    }

    // Возвращает картинку лисы размером size x size пикселей (или null).
    public BufferedImage getFox(int size) {
        prepare(size);
        return foxScaled;
    }

    // Возвращает картинку гуся размером size x size пикселей (или null).
    public BufferedImage getGoose(int size) {
        prepare(size);
        return gooseScaled;
    }

    // Если размер клетки изменился, заново готовим уменьшенные картинки.
    private void prepare(int size) {
        // Наряд мог смениться: берём картинки надетых нарядов (если их нет, обычные).
        Skins.Skin fox = Skins.current(true);
        Skins.Skin goose = Skins.current(false);
        boolean changed = false;
        if (!fox.file.equals(foxFile)) {
            foxFile = fox.file;
            BufferedImage im = Skins.image(fox);
            foxOriginal = im != null ? im : load("fox.png");
            changed = true;
        }
        if (!goose.file.equals(gooseFile)) {
            gooseFile = goose.file;
            BufferedImage im = Skins.image(goose);
            gooseOriginal = im != null ? im : load("goose.png");
            changed = true;
        }
        if (size == scaledSize && !changed) {
            return;
        }
        foxScaled = foxOriginal == null ? null : scale(foxOriginal, size);
        gooseScaled = gooseOriginal == null ? null : scale(gooseOriginal, size);
        scaledSize = size;
    }

    // Уменьшает картинку до size x size. Уменьшаем по шагам вдвое, так край получается гладким.
    private static BufferedImage scale(BufferedImage source, int size) {
        BufferedImage current = source;
        while (current.getWidth() / 2 >= size) {
            current = resize(current, current.getWidth() / 2);
        }
        return resize(current, size);
    }

    // Один шаг изменения размера (квадратная картинка).
    private static BufferedImage resize(BufferedImage source, int size) {
        BufferedImage result = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = result.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(source, 0, 0, size, size, null);
        g.dispose();
        return result;
    }
}
