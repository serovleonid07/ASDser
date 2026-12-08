package frontend;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.List;
import javax.swing.AbstractAction;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.KeyStroke;
import javax.swing.ScrollPaneConstants;

// Страница достижений: заголовок со счётчиком, прокручиваемый список (разделы, медали, полоски прогресса)
// и кнопка «Назад». Это обычная панель внутри главного меню.
public class AchievementsPanel extends JPanel {
    private static final Color GOLD = new Color(0xE0A82E);
    private static final Color TRACK = new Color(0xE3DCCB);
    private static final int ROW_H = 62;
    private static final int GUIDE_ROW_H = 78;
    private static final int HEAD_H = 34;

    private final ListView list;
    private final JLabel counter = new JLabel();
    private final JScrollPane scroll;
    private final MenuStyle.Button backButton;

    public AchievementsPanel(Runnable onBack) {
        this(onBack, false);
    }

    // guide = true: страница «Секреты» с подсказками, как получить достижения.
    public AchievementsPanel(Runnable onBack, boolean guide) {
        this.list = new ListView(guide);
        setOpaque(false);
        setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));

        add(Box.createVerticalStrut(2));
        JLabel title = new JLabel(guide ? "Секреты" : "Достижения");
        title.setFont(new Font(Font.SERIF, Font.BOLD, 30));
        title.setForeground(MenuStyle.ORANGE_DOWN);
        title.setAlignmentX(Component.CENTER_ALIGNMENT);
        add(title);
        counter.setText(guide ? "Как получить достижения" : "Получено: " + Achievements.unlockedCount() + " из " + Achievements.all().size());
        counter.setFont(MenuStyle.font(Font.BOLD, 14));
        counter.setForeground(MenuStyle.TEXT);
        counter.setAlignmentX(Component.CENTER_ALIGNMENT);
        add(Box.createVerticalStrut(2));
        add(counter);
        add(Box.createVerticalStrut(8));

        scroll = new JScrollPane(list, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
                ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.setBorder(null);
        scroll.getVerticalScrollBar().setUnitIncrement(24);
        scroll.setAlignmentX(Component.CENTER_ALIGNMENT);
        scroll.setPreferredSize(new Dimension(500, 470));
        add(scroll);
        add(Box.createVerticalStrut(8));

        backButton = new MenuStyle.Button("Назад");
        backButton.setPreferredSize(new Dimension(380, 44));
        backButton.setMaximumSize(new Dimension(380, 44));
        backButton.setAlignmentX(Component.CENTER_ALIGNMENT);
        backButton.addActionListener(e -> onBack.run());
        add(backButton);
        add(Box.createVerticalStrut(2));

        bindKey(backButton, KeyEvent.VK_ENTER, backButton::doClick);
        bindKey(backButton, KeyEvent.VK_UP, () -> scrollBy(-1));
        bindKey(backButton, KeyEvent.VK_DOWN, () -> scrollBy(1));
        bindKey(backButton, KeyEvent.VK_PAGE_UP, () -> scrollBy(-6));
        bindKey(backButton, KeyEvent.VK_PAGE_DOWN, () -> scrollBy(6));
    }

    // Показывается страница: обновляем числа, список вверх, фокус на «Назад».
    public void refresh() {
        if (!list.guide) {
            counter.setText("Получено: " + Achievements.unlockedCount() + " из " + Achievements.all().size());
        }
        list.rebuild();
        list.revalidate();
        list.repaint();
        scroll.getVerticalScrollBar().setValue(0);
        backButton.requestFocusInWindow();
    }

    public JComponent getFocusButton() {
        return backButton;
    }

    private void scrollBy(int rows) {
        JScrollBar bar = scroll.getVerticalScrollBar();
        bar.setValue(bar.getValue() + rows * (list.guide ? GUIDE_ROW_H : ROW_H));
    }

    private void bindKey(JComponent c, int key, Runnable action) {
        c.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(key, 0), "ach" + key);
        c.getActionMap().put("ach" + key, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                action.run();
            }
        });
    }

    // Список: строки-заголовки разделов и строки-достижения, всё рисуем сами.
    private static class ListView extends JComponent {
        private final List<Object> rows = new ArrayList<>();   // String (раздел) или Achievements.Def
        private final boolean guide;
        private final int rowH;

        ListView(boolean guide) {
            this.guide = guide;
            this.rowH = guide ? GUIDE_ROW_H : ROW_H;
        }

        void rebuild() {
            rows.clear();
            String group = null;
            for (Achievements.Def d : Achievements.all()) {
                if (!d.group.equals(group)) {
                    group = d.group;
                    rows.add(group);
                }
                rows.add(d);
            }
        }

        @Override
        public Dimension getPreferredSize() {
            int h = 4;
            for (Object row : rows) {
                h += row instanceof String ? HEAD_H : rowH;
            }
            return new Dimension(480, h);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int w = getWidth();
            int y = 4;
            for (Object row : rows) {
                if (row instanceof String) {
                    if (y + HEAD_H >= g.getClipBounds().y && y <= g.getClipBounds().y + g.getClipBounds().height) {
                        g.setFont(MenuStyle.font(Font.BOLD, 15));
                        g.setColor(MenuStyle.ORANGE_DOWN);
                        g.drawString((String) row, 8, y + 24);
                        g.setColor(new Color(0xB9AE9C));
                        g.drawLine(8 + g.getFontMetrics().stringWidth((String) row) + 10, y + 19, w - 8, y + 19);
                    }
                    y += HEAD_H;
                } else {
                    if (y + rowH >= g.getClipBounds().y && y <= g.getClipBounds().y + g.getClipBounds().height) {
                        if (guide) {
                            paintGuideRow(g, (Achievements.Def) row, y, w);
                        } else {
                            paintRow(g, (Achievements.Def) row, y, w);
                        }
                    }
                    y += rowH;
                }
            }
            g.dispose();
        }

        // Строка страницы «Секреты»: название и подсказка. У скрытых неполученных только загадка.
        private void paintGuideRow(Graphics2D g, Achievements.Def d, int y, int w) {
            boolean done = Achievements.isUnlocked(d);
            boolean secret = Achievements.isHidden(d) && !done;
            g.setColor(done ? new Color(255, 246, 214, 235) : new Color(255, 255, 255, 190));
            g.fill(new RoundRectangle2D.Double(4, y + 2, w - 12, rowH - 6, 16, 16));
            g.setColor(done ? GOLD : new Color(0xCFC6B4));
            g.setStroke(new BasicStroke(1.5f));
            g.draw(new RoundRectangle2D.Double(4, y + 2, w - 12, rowH - 6, 16, 16));
            Achievements.drawMedal(g, 14, y + 16, 40, done);
            int textX = 66;
            int textW = w - textX - 24;
            g.setFont(MenuStyle.font(Font.BOLD, 15));
            g.setColor(secret ? new Color(0x8A7F6E) : MenuStyle.TEXT);
            g.drawString(fit(g, secret ? "Скрытое достижение" : d.title + (done ? "  ✓" : ""), textW), textX, y + 24);
            g.setFont(MenuStyle.font(secret ? Font.ITALIC : Font.PLAIN, 12));
            g.setColor(new Color(0x6B6256));
            drawWrapped(g, secret ? "Подсказка: " + Achievements.hint(d) : Achievements.tip(d), textX, y + 41, textW, 3);
        }

        private void paintRow(Graphics2D g, Achievements.Def d, int y, int w) {
            boolean done = Achievements.isUnlocked(d);
            boolean secret = Achievements.isHidden(d) && !done;
            int progress = Achievements.progress(d);
            g.setColor(done ? new Color(255, 246, 214, 235) : new Color(255, 255, 255, 190));
            g.fill(new RoundRectangle2D.Double(4, y + 2, w - 12, ROW_H - 6, 16, 16));
            g.setColor(done ? GOLD : new Color(0xCFC6B4));
            g.setStroke(new BasicStroke(1.5f));
            g.draw(new RoundRectangle2D.Double(4, y + 2, w - 12, ROW_H - 6, 16, 16));
            Achievements.drawMedal(g, 14, y + 9, 40, done);

            int textX = 66;
            int barW = 96;
            int textW = w - textX - barW - 30;
            g.setFont(MenuStyle.font(Font.BOLD, 15));
            g.setColor(done ? MenuStyle.TEXT : new Color(0x6B6256));
            g.drawString(fit(g, secret ? "???" : d.title, textW), textX, y + 25);
            g.setFont(MenuStyle.font(Font.PLAIN, 12));
            g.setColor(new Color(0x6B6256));
            drawWrapped(g, secret ? "Скрытое достижение: условие станет известно, когда вы его получите. "
                    + "Намёки ищите в правилах, в разделе «Секреты»." : d.desc, textX, y + 41, textW, 2);
            if (secret) {
                g.setFont(MenuStyle.font(Font.BOLD, 12));
                g.setColor(new Color(0x6B6256));
                String q = "???";
                g.drawString(q, w - barW - 20 + (barW - g.getFontMetrics().stringWidth(q)) / 2, y + 36);
                return;
            }

            // Полоска прогресса справа.
            int bx = w - barW - 20;
            int by = y + 30;
            g.setColor(TRACK);
            g.fill(new RoundRectangle2D.Double(bx, by, barW, 10, 10, 10));
            if (progress > 0) {
                g.setColor(done ? GOLD : new Color(0x7DB06A));
                g.fill(new RoundRectangle2D.Double(bx, by, Math.max(10, barW * (double) progress / d.target), 10, 10, 10));
            }
            g.setFont(MenuStyle.font(Font.BOLD, 12));
            g.setColor(done ? new Color(0x9A6B0F) : new Color(0x6B6256));
            String label = done ? "Получено" : progress + " / " + d.target;
            FontMetrics fm = g.getFontMetrics();
            g.drawString(label, bx + (barW - fm.stringWidth(label)) / 2, by - 6);
        }

        // Обрезает строку многоточием под ширину.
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

        // Переносит текст по словам на maxLines строк.
        private static void drawWrapped(Graphics2D g, String text, int x, int y, int w, int maxLines) {
            FontMetrics fm = g.getFontMetrics();
            String[] words = text.split(" ");
            StringBuilder line = new StringBuilder();
            int lines = 0;
            for (int i = 0; i < words.length; i++) {
                String next = line.length() == 0 ? words[i] : line + " " + words[i];
                if (fm.stringWidth(next) > w && line.length() > 0) {
                    g.drawString(line.toString(), x, y + lines * 13);
                    lines++;
                    line = new StringBuilder(words[i]);
                    if (lines >= maxLines) {
                        return;
                    }
                } else {
                    line = new StringBuilder(next);
                }
            }
            if (line.length() > 0 && lines < maxLines) {
                g.drawString(line.toString(), x, y + lines * 13);
            }
        }
    }
}
