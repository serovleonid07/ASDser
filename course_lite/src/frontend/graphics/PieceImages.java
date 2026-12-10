package frontend.graphics;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import javax.imageio.ImageIO;

// Картинки фишек (лиса и гусь). Загружает файлы из папки sources и умеет менять размер под клетку.
// Если картинки не найдены, методы возвращают null, и поле рисует обычные кружки.
public class PieceImages {
    private final BufferedImage foxOriginal = load("fox.png");
    private final BufferedImage gooseOriginal = load("goose.png");

    private BufferedImage foxScaled = null;     // лиса нужного размера (кэш)
    private BufferedImage gooseScaled = null;   // гусь нужного размера (кэш)
    private int scaledSize = -1;                // для какого размера сделан кэш

    // Читает картинку из classpath (jar или папка src). Если не вышло, возвращает null.
    private static BufferedImage load(String name) {
        try (InputStream stream = PieceImages.class.getResourceAsStream("/sources/characters/" + name)) {
            if (stream == null) {
                return null;
            }
            return ImageIO.read(stream);
        } catch (Exception e) {
            return null;
        }
    }

    // Возвращает картинку лисы размером size x size (или null, если картинки нет).
    public BufferedImage getFox(int size) {
        prepare(size);
        return foxScaled;
    }

    // Возвращает картинку гуся размером size x size (или null, если картинки нет).
    public BufferedImage getGoose(int size) {
        prepare(size);
        return gooseScaled;
    }

    // Пересоздаёт кэш, если размер клетки изменился.
    private void prepare(int size) {
        if (size == scaledSize) {
            return;
        }
        foxScaled = scale(foxOriginal, size);
        gooseScaled = scale(gooseOriginal, size);
        scaledSize = size;
    }

    // Плавно уменьшает картинку до size x size.
    private static BufferedImage scale(BufferedImage source, int size) {
        if (source == null || size <= 0) {
            return null;
        }
        BufferedImage result = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = result.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(source, 0, 0, size, size, null);
        g.dispose();
        return result;
    }
}
