package frontend.ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import javax.swing.AbstractAction;
import javax.swing.AbstractButton;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JLayeredPane;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.border.EmptyBorder;

// Игровой экран: поле на весь экран, поверх него прозрачные панели. Слева сверху три палочки (меню)
// и рядом кнопки «отменить ход» и «подсказка», справа сбоку сведения о партии.
public class GamePanel extends JLayeredPane {
    // Что умеет игра: панель только просит, а выполняет окно.
    public interface Actions {
        void newGame(boolean geeseHuman, boolean foxHuman);
        void setLevel(int depth);
        int getLevel();
        boolean isPuzzle();
        void restartPuzzle();
        void puzzleList();
        void undo();
        boolean canUndo();
        void hint();
        int hintsLeft();            // сколько подсказок осталось (-1: без ограничения)
        void info();                // справка и статистика
        void saveGame();
        void loadGame();
        boolean canSaveGame();
        boolean canLoadGame();
        void volume();
        void toggleScreen();
        void mainMenu();
        void exitGame();
    }

    private static final int PAD = 14;
    private static final int BTN = 50;
    private static final int[] DEPTHS = {3, 5, 7};

    private final BoardPanel board;
    private final Actions actions;
    private final HudButton burger = new HudButton(0);
    private final HudButton undo = new HudButton(1);
    private final HudButton hint = new HudButton(2);
    private final HudButton restart = new HudButton(3);
    private final JPanel drop = new JPanel() {
        @Override
        protected void paintComponent(Graphics g) {
            paintCard(g, getWidth(), getHeight(), 218, 24);
        }
    };
    private final InfoPanel info = new InfoPanel();
    private final TurnBar turnBar;
    private MenuStyle.Button saveGameButton;
    private MenuStyle.Button loadGameButton;

    public GamePanel(BoardPanel board, TurnBar turnBar, Actions actions) {
        this.board = board;
        this.actions = actions;
        this.turnBar = turnBar;
        setLayout(null);
        add(board, DEFAULT_LAYER);
        add(info, PALETTE_LAYER);
        add(burger, PALETTE_LAYER);
        add(undo, PALETTE_LAYER);
        add(hint, PALETTE_LAYER);
        add(restart, PALETTE_LAYER);
        add(drop, MODAL_LAYER);
        drop.setVisible(false);
        drop.setOpaque(false);
        drop.setLayout(new BoxLayout(drop, BoxLayout.Y_AXIS));
        info.add(turnBar);

        burger.addActionListener(e -> toggleMenu());
        undo.addActionListener(e -> {
            closeMenu();
            actions.undo();
        });
        restart.addActionListener(e -> {
            closeMenu();
            actions.restartPuzzle();
        });
        hint.addActionListener(e -> {
            closeMenu();
            actions.hint();
        });
        // Щелчок по полю закрывает открытую панель.
        board.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                closeMenu();
            }
        });
        getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "closeMenu");
        getActionMap().put("closeMenu", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                if (drop.isVisible()) {
                    closeMenu();
                }
            }
        });
        getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_F10, 0), "toggleMenu");
        getActionMap().put("toggleMenu", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                toggleMenu();
            }
        });
    }

    // Обновляет кнопки сверху (отмена, подсказка) и счётчик подсказок.
    public void refreshButtons() {
        boolean puzzle = actions.isPuzzle();
        undo.setVisible(!puzzle);
        hint.setVisible(!puzzle);
        restart.setVisible(puzzle);
        undo.setEnabled(actions.canUndo());
        int left = actions.hintsLeft();
        hint.setBadge(left < 0 ? "∞" : String.valueOf(left));
        hint.setEnabled(left != 0);
        if (saveGameButton != null) {
            saveGameButton.setEnabled(actions.canSaveGame());
        }
        if (loadGameButton != null) {
            loadGameButton.setEnabled(actions.canLoadGame());
        }
        repaint();
    }

    // Сведения о партии справа: заголовок и строки.
    public void setInfo(String head, String... lines) {
        info.set(head, lines);
        revalidate();
        repaint();
    }

    public void setTimerVisible(boolean visible) {
        turnBar.setVisible(visible);
        info.revalidate();
    }

    @Override
    public void doLayout() {
        int w = getWidth();
        int h = getHeight();
        board.setBounds(0, 0, w, h);
        burger.setBounds(PAD, PAD, BTN, BTN);
        undo.setBounds(PAD + BTN + 8, PAD, BTN, BTN);
        hint.setBounds(PAD + 2 * (BTN + 8), PAD, BTN, BTN);
        restart.setBounds(PAD + BTN + 8, PAD, BTN, BTN);
        int iw = Math.min(300, Math.max(220, w / 5));
        info.setSize(iw, 10);
        Dimension ip = info.getPreferredSize();
        info.setBounds(w - iw - PAD, PAD, iw, ip.height);
        if (drop.isVisible()) {
            Dimension dp = drop.getPreferredSize();
            drop.setBounds(PAD, PAD + BTN + 8, dp.width, Math.min(dp.height, h - 2 * PAD - BTN - 8));
        }
    }

    // ---------- Выезжающая панель ----------

    public boolean isMenuOpen() {
        return drop.isVisible();
    }

    public void toggleMenu() {
        if (drop.isVisible()) {
            closeMenu();
        } else {
            buildMenu();
            drop.setVisible(true);
            doLayout();
            revalidate();
            repaint();
            if (drop.getComponentCount() > 0) {
                javax.swing.SwingUtilities.invokeLater(() -> {
                    Component first = firstButton(drop);
                    if (first != null) {
                        first.requestFocusInWindow();
                    }
                });
            }
        }
    }

    public void closeMenu() {
        if (drop.isVisible()) {
            drop.setVisible(false);
            repaint();
            board.requestFocusInWindow();
        }
    }

    private static Component firstButton(java.awt.Container c) {
        for (Component k : c.getComponents()) {
            if (k instanceof AbstractButton && k.isFocusable()) {
                return k;
            }
            if (k instanceof java.awt.Container) {
                Component r = firstButton((java.awt.Container) k);
                if (r != null) {
                    return r;
                }
            }
        }
        return null;
    }

    // Собирает содержимое панели заново: для задач набор кнопок свой.
    private void buildMenu() {
        drop.removeAll();
        drop.setBorder(new EmptyBorder(12, 12, 12, 12));
        boolean puzzle = actions.isPuzzle();
        if (puzzle) {
            drop.add(section("Задачи"));
            drop.add(row(small("Задача заново", () -> act(actions::restartPuzzle)),
                    small("Список задач", () -> act(actions::puzzleList))));
        } else {
            drop.add(section("Режим игры"));
            drop.add(row(small("За гусей", () -> act(() -> actions.newGame(true, false))),
                    small("За лису", () -> act(() -> actions.newGame(false, true))),
                    small("Два игрока", () -> act(() -> actions.newGame(true, true)))));
            drop.add(gap());
            drop.add(section("Сложность"));
            ButtonGroup group = new ButtonGroup();
            String[] names = {"Лёгкая", "Средняя", "Сложная"};
            MenuStyle.Toggle[] levels = new MenuStyle.Toggle[3];
            for (int i = 0; i < 3; i++) {
                final int depth = DEPTHS[i];
                levels[i] = new MenuStyle.Toggle(names[i], null);
                tune(levels[i], 13);
                levels[i].setSelected(actions.getLevel() == depth);
                levels[i].addActionListener(e -> actions.setLevel(depth));
                group.add(levels[i]);
            }
            drop.add(row(levels));
        }
        drop.add(gap());
        drop.add(section("Настройки"));
        MenuStyle.Button effects = small("Эффекты: " + (Settings.isEffects() ? "вкл" : "выкл"), null);
        effects.addActionListener(e -> {
            Settings.setEffects(!Settings.isEffects());
            effects.setText("Эффекты: " + (Settings.isEffects() ? "вкл" : "выкл"));
            repaint();
        });
        MenuStyle.Button screen = small("Экран: " + (Settings.isFullscreen() ? "полный" : "окно"), null);
        screen.addActionListener(e -> act(actions::toggleScreen));
        drop.add(row(effects, screen));
        drop.add(Box.createVerticalStrut(4));
        MenuStyle.Button hintMode = small("Подсказки: " + (Settings.isHintsUnlimited() ? "без лимита" : "лимит 3"), null);
        hintMode.addActionListener(e -> {
            Settings.setHintsUnlimited(!Settings.isHintsUnlimited());
            hintMode.setText("Подсказки: " + (Settings.isHintsUnlimited() ? "без лимита" : "лимит 3"));
            refreshButtons();
        });
        drop.add(row(small("Громкость…", () -> act(actions::volume)), hintMode));
        drop.add(Box.createVerticalStrut(4));
        drop.add(themeRow());
        drop.add(gap());
        saveGameButton = small("Сохранить партию", () -> act(actions::saveGame));
        loadGameButton = small("Загрузить партию", () -> act(actions::loadGame));
        drop.add(row(saveGameButton, loadGameButton));
        drop.add(gap());
        drop.add(row(small("Справка и статистика", () -> act(actions::info))));
        drop.add(Box.createVerticalStrut(4));
        drop.add(row(small("В главное меню", () -> act(actions::mainMenu)),
                small("Выход из игры", () -> act(actions::exitGame))));
        drop.setPreferredSize(null);
        Dimension pref = drop.getLayout().preferredLayoutSize(drop);
        drop.setPreferredSize(new Dimension(Math.max(318, pref.width), pref.height));
        // Клавиши по кнопкам.
        installKeysRecursive(drop);
        refreshButtons();
    }

    private void act(Runnable r) {
        closeMenu();
        r.run();
    }

    private JComponent themeRow() {
        MenuStyle.Button prev = small("‹", null);
        MenuStyle.Button next = small("›", null);
        MenuStyle.Button mid = small("Тема: " + Settings.THEME_NAMES[Settings.getTheme()], null);
        prev.addActionListener(e -> shiftTheme(-1, mid));
        next.addActionListener(e -> shiftTheme(1, mid));
        mid.addActionListener(e -> shiftTheme(1, mid));
        JPanel r = new JPanel();
        r.setOpaque(false);
        r.setLayout(new BoxLayout(r, BoxLayout.X_AXIS));
        prev.setPreferredSize(new Dimension(48, 38));
        prev.setMaximumSize(new Dimension(48, 38));
        next.setPreferredSize(new Dimension(48, 38));
        next.setMaximumSize(new Dimension(48, 38));
        mid.setPreferredSize(new Dimension(200, 38));
        mid.setMaximumSize(new Dimension(200, 38));
        r.add(prev);
        r.add(Box.createHorizontalStrut(4));
        r.add(mid);
        r.add(Box.createHorizontalStrut(4));
        r.add(next);
        r.setAlignmentX(Component.LEFT_ALIGNMENT);
        r.setMaximumSize(new Dimension(300, 38));
        return r;
    }

    private void shiftTheme(int d, MenuStyle.Button mid) {
        int n = Settings.THEME_NAMES.length;
        Settings.setTheme((Settings.getTheme() + n + d) % n);
        mid.setText("Тема: " + Settings.THEME_NAMES[Settings.getTheme()]);
        repaint();
    }

    private MenuStyle.Button small(String text, Runnable action) {
        MenuStyle.Button b = new MenuStyle.Button(text);
        tune(b, 13);
        if (action != null) {
            b.addActionListener(e -> action.run());
        }
        return b;
    }

    private static void tune(AbstractButton b, int size) {
        b.setFont(MenuStyle.font(Font.BOLD, size));
        b.setPreferredSize(new Dimension(96, 38));
        b.setMaximumSize(new Dimension(300, 38));
    }

    private static JComponent row(AbstractButton... buttons) {
        JPanel r = new JPanel();
        r.setOpaque(false);
        r.setLayout(new BoxLayout(r, BoxLayout.X_AXIS));
        for (int i = 0; i < buttons.length; i++) {
            if (i > 0) {
                r.add(Box.createHorizontalStrut(4));
            }
            buttons[i].setPreferredSize(new Dimension(300 / buttons.length - 4, 38));
            buttons[i].setMaximumSize(new Dimension(300 / buttons.length - 4, 38));
            r.add(buttons[i]);
        }
        r.setAlignmentX(Component.LEFT_ALIGNMENT);
        r.setMaximumSize(new Dimension(300, 38));
        return r;
    }

    private static JComponent section(String text) {
        JLabel l = new JLabel(text);
        l.setFont(MenuStyle.font(Font.BOLD, 13));
        l.setForeground(MenuStyle.ORANGE_DOWN);
        l.setBorder(new EmptyBorder(0, 4, 3, 0));
        l.setAlignmentX(Component.LEFT_ALIGNMENT);
        return l;
    }

    private static Component gap() {
        return Box.createVerticalStrut(10);
    }

    private static void installKeysRecursive(java.awt.Container c) {
        for (Component k : c.getComponents()) {
            if (k instanceof AbstractButton) {
                GameDialog.installKeys((AbstractButton) k);
            } else if (k instanceof java.awt.Container) {
                installKeysRecursive((java.awt.Container) k);
            }
        }
    }

    // Рисует прозрачную карточку темы.
    static void paintCard(Graphics g0, int w, int h, int alpha, int arc) {
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        Color c = MenuStyle.CARD;
        g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), alpha));
        g.fill(new RoundRectangle2D.Double(0, 0, w - 1, h - 1, arc, arc));
        g.setColor(new Color(MenuStyle.BORDER.getRed(), MenuStyle.BORDER.getGreen(), MenuStyle.BORDER.getBlue(), 200));
        g.setStroke(new BasicStroke(1.5f));
        g.draw(new RoundRectangle2D.Double(0.75, 0.75, w - 2.5, h - 2.5, arc, arc));
        g.dispose();
    }

    // ---------- Сведения о партии ----------
    private class InfoPanel extends JPanel {
        private final JLabel head = new JLabel();
        private final JLabel body = new JLabel();

        InfoPanel() {
            setOpaque(false);
            setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
            setBorder(new EmptyBorder(12, 16, 12, 16));
            head.setFont(MenuStyle.font(Font.BOLD, 19));
            head.setForeground(MenuStyle.ORANGE_DOWN);
            head.setAlignmentX(Component.LEFT_ALIGNMENT);
            body.setFont(MenuStyle.font(Font.PLAIN, 14));
            body.setForeground(MenuStyle.TEXT);
            body.setAlignmentX(Component.LEFT_ALIGNMENT);
            add(head);
            add(Box.createVerticalStrut(4));
            add(body);
            add(Box.createVerticalStrut(6));
        }

        void set(String h, String[] lines) {
            head.setText("<html><div style='width:230px'>" + esc(h) + "</div></html>");
            StringBuilder sb = new StringBuilder("<html><div style='width:230px'>");
            for (int i = 0; i < lines.length; i++) {
                sb.append(i > 0 ? "<br>" : "").append(esc(lines[i]));
            }
            body.setText(sb.append("</div></html>").toString());
        }

        private String esc(String s) {
            return s.replace("&", "&amp;").replace("<", "&lt;");
        }

        @Override
        protected void paintComponent(Graphics g) {
            paintCard(g, getWidth(), getHeight(), 165, 22);
        }
    }

    // ---------- Кнопки сверху ----------
    private static class HudButton extends JButton {
        private final int kind;      // 0 три палочки, 1 отмена хода, 2 подсказка
        private String badge = null;

        HudButton(int kind) {
            this.kind = kind;
            setFocusable(false);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setOpaque(false);
            setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
            setToolTipText(kind == 0 ? "Меню (F10)" : kind == 1 ? "Отменить ход (Ctrl+Z)" : kind == 3 ? "Начать задачу заново" : "Подсказка (H)");
        }

        void setBadge(String text) {
            badge = text;
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            int w = getWidth();
            int h = getHeight();
            boolean on = isEnabled();
            boolean hover = getModel().isRollover() || getModel().isPressed();
            Color c = MenuStyle.CARD;
            g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), hover ? 235 : 175));
            g.fill(new RoundRectangle2D.Double(0, 0, w - 1, h - 1, 16, 16));
            g.setColor(new Color(MenuStyle.BORDER.getRed(), MenuStyle.BORDER.getGreen(), MenuStyle.BORDER.getBlue(), 210));
            g.setStroke(new BasicStroke(1.5f));
            g.draw(new RoundRectangle2D.Double(0.75, 0.75, w - 2.5, h - 2.5, 16, 16));
            Color ink = on ? MenuStyle.ORANGE_DOWN : new Color(MenuStyle.TEXT.getRed(), MenuStyle.TEXT.getGreen(), MenuStyle.TEXT.getBlue(), 90);
            g.setColor(ink);
            g.setStroke(new BasicStroke(3.4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            double cx = w / 2.0;
            double cy = h / 2.0;
            if (kind == 0) {
                for (int i = -1; i <= 1; i++) {
                    g.draw(new java.awt.geom.Line2D.Double(cx - 12, cy + i * 8, cx + 12, cy + i * 8));
                }
            } else if (kind == 1) {
                // Стрелка «назад»: дуга и наконечник.
                g.draw(new Arc2D.Double(cx - 11, cy - 9, 24, 22, -60, 230, Arc2D.OPEN));
                Path2D head = new Path2D.Double();
                head.moveTo(cx - 14, cy - 12);
                head.lineTo(cx - 14, cy - 1);
                head.lineTo(cx - 3, cy - 4);
                head.closePath();
                g.fill(head);
            } else if (kind == 3) {
                // Круговая стрелка «заново».
                g.draw(new Arc2D.Double(cx - 11, cy - 11, 22, 22, 60, 280, Arc2D.OPEN));
                Path2D head = new Path2D.Double();
                head.moveTo(cx + 11, cy - 14);
                head.lineTo(cx + 12, cy - 2);
                head.lineTo(cx + 1, cy - 5);
                head.closePath();
                g.fill(head);
            } else {
                // Лампочка.
                g.draw(new Ellipse2D.Double(cx - 9, cy - 15, 18, 18));
                g.draw(new java.awt.geom.Line2D.Double(cx - 5, cy + 8, cx + 5, cy + 8));
                g.draw(new java.awt.geom.Line2D.Double(cx - 3, cy + 13, cx + 3, cy + 13));
                g.draw(new java.awt.geom.Line2D.Double(cx - 4, cy + 3, cx - 4, cy + 8));
                g.draw(new java.awt.geom.Line2D.Double(cx + 4, cy + 3, cx + 4, cy + 8));
                if (badge != null) {
                    g.setFont(MenuStyle.font(Font.BOLD, 12));
                    int bw = Math.max(18, g.getFontMetrics().stringWidth(badge) + 10);
                    g.setColor(on ? MenuStyle.ORANGE : new Color(0x9A9A9A));
                    g.fill(new RoundRectangle2D.Double(w - bw - 1, h - 17, bw, 17, 10, 10));
                    g.setColor(Color.WHITE);
                    g.drawString(badge, w - bw - 1 + (bw - g.getFontMetrics().stringWidth(badge)) / 2, h - 4);
                }
            }
            g.dispose();
        }
    }
}
