import javax.swing.*;
import java.awt.*;
import java.awt.geom.Line2D;

/**
 * Доп. лабораторная работа №2. Рекурсия и фракталы.
 * Задача 2. Рекурсивное рисование ёлки. Глубину рекурсии задаёт пользователь.
 */
public class RecursiveTree extends JFrame {

    /** Панель, на которой рисуется ёлка. */
    static class TreePanel extends JPanel {
        private int depth = 5;

        TreePanel() {
            setBackground(new Color(160, 205, 155));
        }

        void setDepth(int depth) {
            this.depth = depth;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g;
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(new Color(0, 100, 0));
            g2.setStroke(new BasicStroke(1f));

            double len = getHeight() * 0.80;
            drawTree(g2, getWidth() / 2.0, getHeight() - 20, len, Math.PI / 2, depth);
        }

        /**
         * Рекурсивно рисует ёлку: ствол и по бокам от него уменьшенные копии самой ёлки.
         *
         * @param x, y  начало ствола
         * @param len   длина ствола
         * @param angle направление ствола (радианы, от оси X, вверх = PI/2)
         * @param depth оставшаяся глубина рекурсии
         */
        private void drawTree(Graphics2D g, double x, double y, double len, double angle, int depth) {
            if (depth == 0 || len < 1) return;

            double x2 = x + len * Math.cos(angle);
            double y2 = y - len * Math.sin(angle);
            g.draw(new Line2D.Double(x, y, x2, y2));

            // Боковые ветви: чередуются слева и справа, выше по стволу - короче
            final double[] pos = {0.25, 0.45, 0.65, 0.85};   // доли длины ствола
            final double[] scale = {0.42, 0.38, 0.32, 0.25}; // длина ветви / длина ствола
            final double branchAngle = Math.toRadians(70);   // угол ветви к стволу

            for (int i = 0; i < pos.length; i++) {
                double bx = x + len * pos[i] * Math.cos(angle);
                double by = y - len * pos[i] * Math.sin(angle);
                double side = (i % 2 == 0) ? 1 : -1;
                drawTree(g, bx, by, len * scale[i], angle + side * branchAngle, depth - 1);
            }
            // Верхушка продолжает ствол
            drawTree(g, x2, y2, len * 0.15, angle, depth - 1);
        }
    }

    public RecursiveTree(int startDepth) {
        super("Рекурсивная ёлка");
        TreePanel panel = new TreePanel();
        panel.setDepth(startDepth);

        JSpinner spinner = new JSpinner(new SpinnerNumberModel(startDepth, 0, 8, 1));
        spinner.addChangeListener(e -> panel.setDepth((Integer) spinner.getValue()));

        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        top.add(new JLabel("Глубина рекурсии:"));
        top.add(spinner);

        add(top, BorderLayout.NORTH);
        add(panel, BorderLayout.CENTER);
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(520, 640);
        setLocationRelativeTo(null);
    }

    public static void main(String[] args) {
        int d = args.length > 0 ? Integer.parseInt(args[0]) : 5;
        SwingUtilities.invokeLater(() -> new RecursiveTree(d).setVisible(true));
    }
}
