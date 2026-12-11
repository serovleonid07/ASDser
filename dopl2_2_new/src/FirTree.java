import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Line2D;

/*
 * Рекурсивное рисование ёлки.
 * Ёлка = ствол + много боковых веток, и каждая ветка — тоже уменьшенная ёлка.
 * Ветки внизу длинные, наверху короткие, поэтому общий контур получается конусом.
 */
public class FirTree {
    private static final int BRANCHES = 9;                 // сколько веток на одном стволе
    private static final double START = 0.25;              // где начинаются ветки (доля длины ствола)
    private static final double END = 0.97;                // где заканчиваются
    private static final double BRANCH_ANGLE = Math.toRadians(72); // угол ветки к стволу
    private static final double TOP = 0.12;                // длина верхушки относительно ствола

    // Рисует ёлку с основанием в точке (x, y). Угол angle: PI/2 — строго вверх.
    public static void draw(Graphics2D g, double x, double y, double len, double angle, int depth) {
        if (depth == 0 || len < 1) {
            return;
        }
        // Чем глубже уровень, тем тоньше и светлее линия
        g.setStroke(new BasicStroke(depth >= 6 ? 2f : 1f));
        g.setColor(depth >= 6 ? new Color(90, 55, 25) : new Color(0, 90 + Math.min(depth * 8, 60), 20));

        double x2 = x + len * Math.cos(angle);
        double y2 = y - len * Math.sin(angle);
        g.draw(new Line2D.Double(x, y, x2, y2));

        for (int i = 0; i < BRANCHES; i++) {
            double t = START + (END - START) * i / (BRANCHES - 1);   // место ветки на стволе
            double bx = x + len * t * Math.cos(angle);
            double by = y - len * t * Math.sin(angle);
            double side = (i % 2 == 0) ? 1 : -1;                     // слева и справа по очереди
            double branchLen = len * (0.12 + 0.43 * (1 - t));        // ниже — длиннее
            draw(g, bx, by, branchLen, angle + side * BRANCH_ANGLE, depth - 1);
        }
        draw(g, x2, y2, len * TOP, angle, depth - 1);                // верхушка
    }
}
