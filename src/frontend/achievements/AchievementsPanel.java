package frontend.achievements;

import backend.bot.*;
import backend.core.*;
import backend.modes.*;
import frontend.effects.*;
import frontend.graphics.*;
import frontend.sound.*;
import frontend.themes.*;
import frontend.ui.*;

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

    // Цвет раздела: фон карточки, рамка, цвета текста и полоски. Для «Смены суток» фон двухцветный.
    private static final class Style {
        final Color fill, fillDone, border, text, sub, bar, head;
        final Color fill2;   // второй цвет градиента (может быть null)

        Style(int fill, int fillDone, int border, int text, int sub, int bar, int head, int fill2) {
            this.fill = new Color(fill);
            this.fillDone = new Color(fillDone);
            this.border = new Color(border);
            this.text = new Color(text);
            this.sub = new Color(sub);
            this.bar = new Color(bar);
            this.head = new Color(head);
            this.fill2 = fill2 < 0 ? null : new Color(fill2);
        }
    }

    private static Style style(String group) {
        switch (group) {
            case "Сад":
                return new Style(0xEAF5E1, 0xD6EDC2, 0x8DBB74, 0x2F4A25, 0x4F6B43, 0x5FA04A, 0x4C8A3A, -1);
            case "Живность":
                return new Style(0xFBE8D2, 0xF8D6AE, 0xD9955A, 0x5A3514, 0x7A5330, 0xD9822B, 0xC06A1E, -1);
            case "Зима":
                return new Style(0xF7FBFF, 0xFFFFFF, 0xA9C9E3, 0x35506B, 0x5C7690, 0x7FB3DD, 0x5E92BD, -1);
            case "Вечер":
                return new Style(0x2B3157, 0x3A4175, 0x6F78B8, 0xF1EEFF, 0xB9BEE6, 0xF2D675, 0x4B518A, -1);
            case "Смена суток":
                return new Style(0xFFD9B0, 0xFFE3A8, 0x8A74A8, 0x2E2347, 0x4A3D63, 0xE29A4B, 0x8A6FA8, 0x9FA3DB);
            case "Дождь":
                return new Style(0xDDE6EC, 0xC9D8E2, 0x7C97AB, 0x2B3F4E, 0x4A6272, 0x4F86AD, 0x4F7893, -1);
            case "Партии против компьютера":
                return new Style(0xF2DCD3, 0xEBC8B8, 0xB26E5A, 0x4E2418, 0x74483A, 0xB5503A, 0x9A4632, -1);
            case "Игра и задачи":
                return new Style(0xEBE4F7, 0xDCD0F0, 0x9D8BC4, 0x3A2C5C, 0x5B4D80, 0x8467C4, 0x6E55A8, -1);
            case "Наряды":
                return new Style(0xFBE4EC, 0xFFE9C9, 0xD98BA6, 0x5A2438, 0x7C4458, 0xD9688C, 0xB84A70, -1);
            default:
                return new Style(0xFFFFFF, 0xFFF6D6, 0xCFC6B4, 0x3A2A10, 0x6B6256, 0x7DB06A, 0xC06A1E, -1);
        }
    }

    private static void paintCardBack(Graphics2D g, Style st, boolean done, int y, int w, int h) {
        RoundRectangle2D.Double r = new RoundRectangle2D.Double(4, y + 2, w - 12, h - 6, 16, 16);
        if (st.fill2 != null) {
            g.setPaint(new java.awt.GradientPaint(4, 0, done ? st.fillDone : st.fill, w - 8, 0, st.fill2));
        } else {
            g.setColor(done ? st.fillDone : st.fill);
        }
        g.fill(r);
        g.setColor(done ? GOLD : st.border);
        g.setStroke(new BasicStroke(done ? 2.2f : 1.5f));
        g.draw(r);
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
                        g.setColor(style((String) row).head);
                        g.drawString((String) row, 8, y + 24);
                        g.setColor(style((String) row).head);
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
            Style st = style(d.group);
            paintCardBack(g, st, done, y, w, rowH);
            Achievements.drawMedal(g, 14, y + 16, 40, done);
            int textX = 66;
            int textW = w - textX - 24;
            g.setFont(MenuStyle.font(Font.BOLD, 15));
            g.setColor(secret ? st.sub : st.text);
            g.drawString(fit(g, secret ? "Скрытое достижение" : d.title + (done ? "  ✓" : ""), textW), textX, y + 24);
            g.setFont(MenuStyle.font(secret ? Font.ITALIC : Font.PLAIN, 12));
            g.setColor(st.sub);
            drawWrapped(g, secret ? "Подсказка: " + Achievements.hint(d) : Achievements.tip(d), textX, y + 41, textW, 3);
        }

        private void paintRow(Graphics2D g, Achievements.Def d, int y, int w) {
            boolean done = Achievements.isUnlocked(d);
            boolean secret = Achievements.isHidden(d) && !done;
            int progress = Achievements.progress(d);
            Style st = style(d.group);
            paintCardBack(g, st, done, y, w, ROW_H);
            Achievements.drawMedal(g, 14, y + 9, 40, done);

            int textX = 66;
            int barW = 96;
            int textW = w - textX - barW - 30;
            g.setFont(MenuStyle.font(Font.BOLD, 15));
            g.setColor(done ? st.text : st.sub);
            g.drawString(fit(g, secret ? "???" : d.title, textW), textX, y + 25);
            g.setFont(MenuStyle.font(Font.PLAIN, 12));
            g.setColor(st.sub);
            drawWrapped(g, secret ? "Скрытое достижение. Намёки ищите в правилах, в разделе «Секреты»." : d.desc, textX, y + 41, textW, 2);
            if (secret) {
                g.setFont(MenuStyle.font(Font.BOLD, 12));
                g.setColor(st.sub);
                String q = "???";
                g.drawString(q, w - barW - 20 + (barW - g.getFontMetrics().stringWidth(q)) / 2, y + 36);
                return;
            }

            // Полоска прогресса справа.
            int bx = w - barW - 20;
            int by = y + 30;
            g.setColor(st.fill2 != null || st.text.getRed() > 200 ? new Color(0, 0, 0, 50) : TRACK);
            g.fill(new RoundRectangle2D.Double(bx, by, barW, 10, 10, 10));
            if (progress > 0) {
                g.setColor(done ? GOLD : st.bar);
                g.fill(new RoundRectangle2D.Double(bx, by, Math.max(10, barW * (double) progress / d.target), 10, 10, 10));
            }
            g.setFont(MenuStyle.font(Font.BOLD, 12));
            g.setColor(done ? (st.text.getRed() > 200 ? GOLD : new Color(0x9A6B0F)) : st.sub);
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
