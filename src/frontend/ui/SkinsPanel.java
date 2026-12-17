package frontend.ui;

import backend.bot.*;
import backend.core.*;
import backend.modes.*;
import frontend.achievements.*;
import frontend.effects.*;
import frontend.graphics.*;
import frontend.sound.*;
import frontend.themes.*;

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
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.swing.AbstractAction;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.KeyStroke;
import javax.swing.ScrollPaneConstants;
import javax.swing.ToolTipManager;

// Страница «Наряды»: коллекция скинов лисы и гуся. Открытые можно надеть щелчком, закрытые показаны серым
// силуэтом с зашифрованной подписью; при наведении появляется неочевидная подсказка.
public class SkinsPanel extends JPanel {
    private static final int CARD_W = 148;
    private static final int CARD_H = 156;
    private static final int GAP = 8;
    private static final int HEAD_H = 34;
    private static final Color GOLD = new Color(0xE0A82E);

    private final GridView grid = new GridView();
    private final JLabel counter = new JLabel();
    private final MenuStyle.Button autoButton;
    private final MenuStyle.Button backButton;
    private final JScrollPane scroll;

    public SkinsPanel(Runnable onBack) {
        setOpaque(false);
        setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
        add(Box.createVerticalStrut(2));
        JLabel title = new JLabel("Наряды");
        title.setFont(new Font(Font.SERIF, Font.BOLD, 30));
        title.setForeground(MenuStyle.ORANGE_DOWN);
        title.setAlignmentX(Component.CENTER_ALIGNMENT);
        add(title);
        counter.setFont(MenuStyle.font(Font.BOLD, 14));
        counter.setForeground(MenuStyle.TEXT);
        counter.setAlignmentX(Component.CENTER_ALIGNMENT);
        counter.setText(counterText());
        add(Box.createVerticalStrut(2));
        add(counter);
        add(Box.createVerticalStrut(6));

        autoButton = new MenuStyle.Button(autoText());
        autoButton.setFont(MenuStyle.font(Font.BOLD, 13));
        autoButton.setPreferredSize(new Dimension(380, 34));
        autoButton.setMaximumSize(new Dimension(380, 34));
        autoButton.setAlignmentX(Component.CENTER_ALIGNMENT);
        autoButton.addActionListener(e -> {
            Settings.setSkinAuto(!Settings.isSkinAuto());
            autoButton.setText(autoText());
            grid.repaint();
        });
        add(autoButton);
        add(Box.createVerticalStrut(8));

        scroll = new JScrollPane(grid, ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,
                ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.setBorder(null);
        scroll.getVerticalScrollBar().setUnitIncrement(24);
        scroll.setAlignmentX(Component.CENTER_ALIGNMENT);
        scroll.setPreferredSize(new Dimension(500, 430));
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
        bindKey(backButton, KeyEvent.VK_PAGE_UP, () -> scrollBy(-3));
        bindKey(backButton, KeyEvent.VK_PAGE_DOWN, () -> scrollBy(3));
        ToolTipManager.sharedInstance().registerComponent(grid);
    }

    private static String autoText() {
        return "Подбирать наряд по теме: " + (Settings.isSkinAuto() ? "вкл" : "выкл");
    }

    private static String counterText() {
        int open = 0;
        for (Skins.Skin s : Skins.all()) {
            if (!Skins.isDefault(s) && Skins.isUnlocked(s)) {
                open++;
            }
        }
        return "Открыто: " + open + " из " + Skins.openableCount();
    }

    public void refresh() {
        Skins.refresh();
        counter.setText(counterText());
        autoButton.setText(autoText());
        grid.rebuild();
        grid.revalidate();
        grid.repaint();
        scroll.getVerticalScrollBar().setValue(0);
        backButton.requestFocusInWindow();
    }

    public JComponent getFocusButton() {
        return backButton;
    }

    private void scrollBy(int rows) {
        javax.swing.JScrollBar bar = scroll.getVerticalScrollBar();
        bar.setValue(bar.getValue() + rows * (CARD_H + GAP));
    }

    private void bindKey(JComponent c, int key, Runnable action) {
        c.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(key, 0), "skin" + key);
        c.getActionMap().put("skin" + key, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                action.run();
            }
        });
    }

    // Закрытый наряд: подпись, где видна только первая буква каждого слова.
    static String cipher(String title) {
        StringBuilder sb = new StringBuilder();
        boolean wordStart = true;
        for (char c : title.toCharArray()) {
            if (c == ' ') {
                sb.append(' ');
                wordStart = true;
            } else {
                sb.append(wordStart ? c : '•');
                wordStart = false;
            }
        }
        return sb.toString();
    }

    private static final Map<String, BufferedImage> silhouettes = new HashMap<>();

    // Серый силуэт по форме картинки.
    private static BufferedImage silhouette(Skins.Skin s) {
        BufferedImage cached = silhouettes.get(s.id);
        if (cached != null) {
            return cached;
        }
        BufferedImage src = Skins.image(s);
        if (src == null) {
            return null;
        }
        BufferedImage out = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < src.getHeight(); y++) {
            for (int x = 0; x < src.getWidth(); x++) {
                int a = (src.getRGB(x, y) >>> 24) & 0xFF;
                if (a > 0) {
                    out.setRGB(x, y, ((int) (a * 0.8) << 24) | 0x6E6A76);
                }
            }
        }
        silhouettes.put(s.id, out);
        return out;
    }

    // Сетка карточек: заголовки «Лиса» и «Гуси», в каждой секции карточки по три в ряд.
    private static class GridView extends JComponent {
        private final List<Object> items = new ArrayList<>();   // String (заголовок) или Skins.Skin
        private int hover = -1;

        GridView() {
            rebuild();
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    int i = indexAt(e.getX(), e.getY());
                    if (i >= 0 && items.get(i) instanceof Skins.Skin) {
                        Skins.Skin s = (Skins.Skin) items.get(i);
                        if (Skins.isUnlocked(s)) {
                            Skins.equip(s);
                            repaint();
                        }
                    }
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hover = -1;
                    repaint();
                }
            });
            addMouseMotionListener(new MouseAdapter() {
                @Override
                public void mouseMoved(MouseEvent e) {
                    int i = indexAt(e.getX(), e.getY());
                    if (i != hover) {
                        hover = i;
                        boolean hand = i >= 0 && items.get(i) instanceof Skins.Skin && Skins.isUnlocked((Skins.Skin) items.get(i));
                        setCursor(java.awt.Cursor.getPredefinedCursor(hand ? java.awt.Cursor.HAND_CURSOR : java.awt.Cursor.DEFAULT_CURSOR));
                        repaint();
                    }
                }
            });
        }

        void rebuild() {
            items.clear();
            items.add("Лиса");
            for (Skins.Skin s : Skins.all()) {
                if (s.fox) {
                    items.add(s);
                }
            }
            items.add("Гуси");
            for (Skins.Skin s : Skins.all()) {
                if (!s.fox) {
                    items.add(s);
                }
            }
        }

        private int perRow() {
            return Math.max(1, (getWidth() - GAP) / (CARD_W + GAP));
        }

        // Положение элемента: {x, y, ширина, высота}.
        private int[] layoutOf(int index) {
            int cols = Math.max(1, Math.min(3, perRow()));
            int y = 4;
            int col = 0;
            int left = (getWidth() - (cols * CARD_W + (cols - 1) * GAP)) / 2;
            for (int i = 0; i <= index; i++) {
                Object it = items.get(i);
                if (it instanceof String) {
                    if (col != 0) {
                        y += CARD_H + GAP;
                        col = 0;
                    }
                    if (i == index) {
                        return new int[]{0, y, getWidth(), HEAD_H};
                    }
                    y += HEAD_H;
                } else {
                    if (i == index) {
                        return new int[]{left + col * (CARD_W + GAP), y, CARD_W, CARD_H};
                    }
                    col++;
                    if (col >= cols) {
                        col = 0;
                        y += CARD_H + GAP;
                    }
                }
            }
            return new int[]{0, 0, 0, 0};
        }

        private int indexAt(int x, int y) {
            for (int i = 0; i < items.size(); i++) {
                int[] r = layoutOf(i);
                if (items.get(i) instanceof Skins.Skin && x >= r[0] && x < r[0] + r[2] && y >= r[1] && y < r[1] + r[3]) {
                    return i;
                }
            }
            return -1;
        }

        @Override
        public String getToolTipText(MouseEvent e) {
            int i = indexAt(e.getX(), e.getY());
            if (i < 0) {
                return null;
            }
            Skins.Skin s = (Skins.Skin) items.get(i);
            if (Skins.isUnlocked(s)) {
                return s.rare ? "Редкий наряд. Щёлкните, чтобы надеть." : "Щёлкните, чтобы надеть.";
            }
            return s.hint;
        }

        @Override
        public Dimension getPreferredSize() {
            if (items.isEmpty()) {
                return new Dimension(480, 100);
            }
            int[] last = layoutOf(items.size() - 1);
            return new Dimension(480, last[1] + last[3] + 8);
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            for (int i = 0; i < items.size(); i++) {
                int[] r = layoutOf(i);
                if (r[1] + r[3] < g.getClipBounds().y || r[1] > g.getClipBounds().y + g.getClipBounds().height) {
                    continue;
                }
                Object it = items.get(i);
                if (it instanceof String) {
                    g.setFont(MenuStyle.font(Font.BOLD, 15));
                    g.setColor(MenuStyle.ORANGE_DOWN);
                    g.drawString((String) it, 8, r[1] + 24);
                    g.setColor(MenuStyle.BORDER);
                    g.drawLine(8 + g.getFontMetrics().stringWidth((String) it) + 10, r[1] + 19, getWidth() - 8, r[1] + 19);
                } else {
                    paintCard(g, (Skins.Skin) it, r, i == hover);
                }
            }
            g.dispose();
        }

        private void paintCard(Graphics2D g, Skins.Skin s, int[] r, boolean hovered) {
            boolean open = Skins.isUnlocked(s);
            boolean worn = open && Skins.current(s.fox) == s;
            boolean chosen = open && Skins.chosen(s.fox) == s;
            Color fill = open ? new Color(255, 255, 255, hovered ? 235 : 205) : new Color(215, 210, 200, hovered ? 190 : 150);
            g.setColor(fill);
            g.fill(new RoundRectangle2D.Double(r[0], r[1], r[2], r[3], 18, 18));
            g.setColor(worn ? MenuStyle.ORANGE : (s.rare && open ? GOLD : new Color(0xCFC6B4)));
            g.setStroke(new BasicStroke(worn ? 3f : 1.5f));
            g.draw(new RoundRectangle2D.Double(r[0] + 1, r[1] + 1, r[2] - 2, r[3] - 2, 18, 18));
            BufferedImage img = open ? Skins.image(s) : silhouette(s);
            int size = 96;
            if (img != null) {
                g.drawImage(img, r[0] + (r[2] - size) / 2, r[1] + 10, size, size, null);
            }
            g.setFont(MenuStyle.font(Font.BOLD, 13));
            FontMetrics fm = g.getFontMetrics();
            String name = open ? s.title : cipher(s.title);
            g.setColor(open ? MenuStyle.TEXT : new Color(0x7A7466));
            g.drawString(fit(fm, name, r[2] - 10), r[0] + (r[2] - Math.min(fm.stringWidth(name), r[2] - 10)) / 2, r[1] + 126);
            g.setFont(MenuStyle.font(Font.PLAIN, 11));
            fm = g.getFontMetrics();
            String note = open ? (worn ? (chosen ? "Надето" : "Надето по теме") : "Открыто") : "Закрыто";
            if (s.rare && !open) {
                note = "Редкий · закрыто";
            }
            g.setColor(worn ? MenuStyle.ORANGE_DOWN : new Color(0x7A7466));
            g.drawString(note, r[0] + (r[2] - fm.stringWidth(note)) / 2, r[1] + 144);
            if (s.rare) {
                Achievements.drawMedal(g, r[0] + r[2] - 30, r[1] + 6, 22, open);
            }
        }

        private static String fit(FontMetrics fm, String text, int w) {
            if (fm.stringWidth(text) <= w) {
                return text;
            }
            String s = text;
            while (s.length() > 1 && fm.stringWidth(s + "…") > w) {
                s = s.substring(0, s.length() - 1);
            }
            return s + "…";
        }
    }
}
