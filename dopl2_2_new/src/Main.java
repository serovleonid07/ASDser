import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;

/*
 * Доп. лабораторная работа № 2. Рекурсия и фракталы.
 * Задача 2. Рекурсивное рисование ёлки.
 * Глубину рекурсии пользователь задаёт в поле сверху (от 1 до 6).
 */
public class Main {
    // Точка входа: создаёт окно с полем для глубины и панелью рисования.
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            TreePanel panel = new TreePanel();

            JSpinner spinner = new JSpinner(new SpinnerNumberModel(4, 1, 6, 1));
            spinner.addChangeListener(e -> panel.setDepth((Integer) spinner.getValue()));
            panel.setDepth(4);

            JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
            top.add(new JLabel("Глубина рекурсии:"));
            top.add(spinner);

            JFrame frame = new JFrame("Доп. лаб. 2. Ёлка");
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.add(top, BorderLayout.NORTH);
            frame.add(panel, BorderLayout.CENTER);
            frame.setSize(640, 700);
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);
        });
    }

    // Панель, на которой рисуется ёлка.
    static class TreePanel extends JPanel {
        private int depth = 4;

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
            double len = getHeight() * 0.72;
            FirTree.draw(g2, getWidth() / 2.0, getHeight() - 40, len, Math.PI / 2, depth);
        }
    }
}
