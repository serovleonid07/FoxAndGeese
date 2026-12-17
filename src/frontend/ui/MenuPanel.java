package frontend.ui;

import backend.bot.*;
import backend.core.*;
import backend.modes.*;
import frontend.achievements.*;
import frontend.effects.*;
import frontend.graphics.*;
import frontend.sound.*;
import frontend.themes.*;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagLayout;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import javax.swing.AbstractAction;
import javax.swing.AbstractButton;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.ImageIcon;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollBar;
import javax.swing.JScrollPane;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;

// Стартовое меню игры. Три страницы:
//   main     - главная: против компьютера, против человека, правила, выход;
//   computer - настройки игры против компьютера: за кого играем и какая сложность;
//   rules    - подробные правила;
//   stats    - статистика (две вкладки);
//   puzzles  - список задач;
//   two      - настройки партии двух игроков (таймер на ход).
// Управление: мышь, а также стрелки (переход между кнопками), Enter (нажать), Esc (назад).
public class MenuPanel extends JPanel {
    // Что меню сообщает окну игры.
    public interface Listener {
        // Начать партию. geeseHuman / foxHuman: true, если за эту сторону играет человек.
        void onStart(boolean geeseHuman, boolean foxHuman, int depth);

        // Начать партию двух игроков. turnSeconds: время на ход в секундах, 0 — без таймера.
        void onStartTwoPlayers(int turnSeconds);

        // Начать задачу с номером index (с нуля).
        void onStartPuzzle(int index);

        // Выйти из программы.
        void onExit();

        // Пользователь переключил полноэкранный режим (значение уже записано в Settings).
        default void onToggleFullscreen() {
        }

        default boolean hasSavedGame() {
            return false;
        }

        default void onLoadSavedGame() {
        }
    }

    private static final String PAGE_MAIN = "main";
    private static final String PAGE_PLAY = "play";
    private static final String PAGE_COMPUTER = "computer";
    private static final String PAGE_RULES = "rules";
    private static final String PAGE_STATS = "stats";
    private static final String PAGE_ACH = "achievements";
    private static final String PAGE_GUIDE = "guide";
    private static final String PAGE_VOLUME = "volume";
    private static final String PAGE_SKINS = "skins";
    private static final String PAGE_PUZZLES = "puzzles";
    private static final String PAGE_TWO = "two";

    private static final int[] TURN_SECONDS = {0, 15, 30, 60};   // варианты времени на ход
    private static final String[] TURN_NAMES = {"Без таймера", "15 с", "30 с", "60 с"};
    private static final String[] TURN_HINTS = {
            "Думайте сколько нужно: время на ход не ограничено.",
            "На каждый ход даётся 15 секунд. Не успели — вы проиграли партию.",
            "На каждый ход даётся 30 секунд. Не успели — вы проиграли партию.",
            "На каждый ход даётся 60 секунд. Не успели — вы проиграли партию."};

    private static final int[] DEPTHS = {3, 5, 7};   // глубина поиска для лёгкой, средней, сложной
    private static final String[] DEPTH_NAMES = {"Лёгкая", "Средняя", "Сложная"};
    private static final String[] DEPTH_HINTS = {
            "Компьютер просчитывает 3 хода вперёд. Хорошо, чтобы освоить правила.",
            "Компьютер просчитывает 5 ходов вперёд. Обычная партия.",
            "Компьютер просчитывает 7 ходов вперёд. Играет внимательно, ошибок почти не прощает."};

    private static final String[] SIDE_HINTS = {
            "Вы ходите первыми и стараетесь запереть лису. Лису поставит компьютер.",
            "Вы выбираете стартовую клетку лисы и стараетесь съесть 11 гусей. Гуси (компьютер) ходят первыми."};

    private final Listener listener;
    private final PieceImages images = new PieceImages();
    private final BackgroundImage background = new BackgroundImage();
    private final ThemeEffects effects = new ThemeEffects(this, background);   // живые эффекты тем
    private JPanel cardPanel;                         // светлая карточка с кнопками (поверх неё эффекты не нажимаются)
    private final CardLayout cards = new CardLayout();
    private final JPanel pages = new JPanel(cards);   // страницы меню лежат друг на друге
    private String currentPage = PAGE_MAIN;
    private final StatsPanel statsPanel = new StatsPanel(() -> showPage(PAGE_MAIN));   // страница статистики
    private final SkinsPanel skinsPanel = new SkinsPanel(() -> showPage(PAGE_MAIN));
    private final VolumePanel volumePanel = new VolumePanel(() -> showPage(PAGE_MAIN));
    private final AchievementsPanel guidePanel = new AchievementsPanel(() -> showPage(PAGE_RULES), true);   // «Секреты»: подсказки к достижениям
    private final AchievementsPanel achPanel = new AchievementsPanel(() -> showPage(PAGE_MAIN));   // страница достижений

    // Настройки игры против компьютера.
    private boolean playAsGeese = true;
    private int depthIndex = 1;                       // по умолчанию средняя
    private JLabel depthHint;                         // подсказка под сложностью
    private JLabel sideHint;                          // подсказка под выбором стороны

    // Настройки партии двух игроков и список задач.
    private int turnIndex = 0;                        // выбранный вариант времени на ход
    private JLabel turnHint;
    private MenuStyle.Toggle[] turnToggles;
    private static final int PUZZLE_SLOTS = 24;          // наибольшее число задач одного уровня с запасом
    private final PuzzleButton[] puzzleButtons = new PuzzleButton[PUZZLE_SLOTS];
    private final int[] puzzleAt = new int[PUZZLE_SLOTS];  // номер задачи, которую открывает кнопка
    private final MenuStyle.Toggle[] levelToggles = new MenuStyle.Toggle[3];
    private int puzzleLevel = 0;                          // какой уровень показан
    private JLabel puzzleSummary;                     // «Решено: 3 из 12»
    private MenuStyle.Button twoStartButton;
    private MenuStyle.Button puzzlesFirstButton;

    // Кнопки, на которые ставим фокус при показе страницы.
    private MenuStyle.Button mainFirstButton;
    private MenuStyle.Button playFirstButton;
    private MenuStyle.Button continueButton;
    private MenuStyle.Button computerStartButton;
    private MenuStyle.Button rulesBackButton;
    private JScrollBar rulesScrollBar;

    public MenuPanel(Listener listener) {
        this.listener = listener;
        setLayout(new GridBagLayout());          // карточка по центру окна
        setPreferredSize(new Dimension(640, 700));

        // Карточка: светлый скруглённый прямоугольник с текстом и кнопками.
        JPanel card = new JPanel(new BorderLayout()) {
            @Override
            protected void paintComponent(Graphics g0) {
                Graphics2D g = (Graphics2D) g0.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(MenuStyle.CARD);
                g.fillRoundRect(0, 0, getWidth(), getHeight(), 30, 30);
                g.setColor(MenuStyle.BORDER);
                g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 30, 30);
                g.dispose();
            }
        };
        card.setOpaque(false);
        card.setBorder(new EmptyBorder(14, 18, 14, 18));
        card.setPreferredSize(new Dimension(580, 650));
        cardPanel = card;

        pages.setOpaque(false);
        pages.add(createMainPage(), PAGE_MAIN);
        pages.add(createPlayPage(), PAGE_PLAY);
        pages.add(createComputerPage(), PAGE_COMPUTER);
        pages.add(createRulesPage(), PAGE_RULES);
        pages.add(statsPanel, PAGE_STATS);
        pages.add(achPanel, PAGE_ACH);
        pages.add(guidePanel, PAGE_GUIDE);
        pages.add(volumePanel, PAGE_VOLUME);
        pages.add(skinsPanel, PAGE_SKINS);
        pages.add(createPuzzlesPage(), PAGE_PUZZLES);
        pages.add(createTwoPlayersPage(), PAGE_TWO);
        card.add(pages, BorderLayout.CENTER);
        add(card);

        // Esc: из вложенной страницы назад в главное меню.
        getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "back");
        getActionMap().put("back", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                if (PAGE_COMPUTER.equals(currentPage) || PAGE_TWO.equals(currentPage) || PAGE_PUZZLES.equals(currentPage)) {
                    showPage(PAGE_PLAY);
                } else if (PAGE_GUIDE.equals(currentPage)) {
                    showPage(PAGE_RULES);
                } else if (!PAGE_MAIN.equals(currentPage)) {
                    showPage(PAGE_MAIN);
                }
            }
        });
        // Щелчки по фону вокруг карточки: яблоки, цветы, деревья.
        addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mousePressed(java.awt.event.MouseEvent e) {
                if (!overCard(e.getX(), e.getY())) {
                    effects.click(e.getX(), e.getY());
                }
            }
        });
        addMouseMotionListener(new java.awt.event.MouseMotionAdapter() {
            @Override
            public void mouseMoved(java.awt.event.MouseEvent e) {
                boolean interactive = !overCard(e.getX(), e.getY()) && effects.hit(e.getX(), e.getY());
                setCursor(interactive ? java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR)
                        : java.awt.Cursor.getDefaultCursor());
            }
        });
        showPage(PAGE_MAIN);
    }

    // Находится ли точка над карточкой меню.
    private boolean overCard(int x, int y) {
        return cardPanel != null && cardPanel.getBounds().contains(x, y);
    }

    // ---------- Фон ----------
    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        BufferedImage image = background.get(getWidth(), getHeight());
        if (image != null) {
            g.drawImage(image, (getWidth() - image.getWidth()) / 2, (getHeight() - image.getHeight()) / 2, null);
        } else {
            g.setColor(new Color(0xBFE3A5));
            g.fillRect(0, 0, getWidth(), getHeight());
        }
        effects.paintBack((Graphics2D) g);   // заплатки, лежащие яблоки, тьма с фонариком
    }

    // Снег, бабочки и светлячки рисуем после всех кнопок, поверх них.
    @Override
    public void paint(Graphics g) {
        super.paint(g);
        effects.paintFront((Graphics2D) g);
    }

    // ---------- Переключение страниц ----------

    // Показывает страницу и ставит фокус на главную кнопку страницы.
    public void showPage(String name) {
        currentPage = name;
        cards.show(pages, name);
        SwingUtilities.invokeLater(() -> {
            if (PAGE_MAIN.equals(name) && mainFirstButton != null) {
                mainFirstButton.requestFocusInWindow();
            } else if (PAGE_PLAY.equals(name) && playFirstButton != null) {
                playFirstButton.requestFocusInWindow();
            } else if (PAGE_COMPUTER.equals(name) && computerStartButton != null) {
                computerStartButton.requestFocusInWindow();
            } else if (PAGE_RULES.equals(name) && rulesBackButton != null) {
                rulesBackButton.requestFocusInWindow();
            } else if (PAGE_STATS.equals(name)) {
                statsPanel.refresh();
            } else if (PAGE_ACH.equals(name)) {
                achPanel.refresh();
            } else if (PAGE_GUIDE.equals(name)) {
                guidePanel.refresh();
            } else if (PAGE_SKINS.equals(name)) {
                skinsPanel.refresh();
            } else if (PAGE_VOLUME.equals(name)) {
                volumePanel.getFocusButton().requestFocusInWindow();
            } else if (PAGE_PUZZLES.equals(name)) {
                refreshPuzzles();
                puzzlesFirstButton.requestFocusInWindow();
            } else if (PAGE_TWO.equals(name) && twoStartButton != null) {
                twoStartButton.requestFocusInWindow();
            }
        });
    }

    // Открывает список задач (например, из меню игры).
    public void showPuzzles() {
        showPage(PAGE_PUZZLES);
    }

    // Открывает список задач на нужном уровне.
    public void showPuzzles(int level) {
        puzzleLevel = Math.max(0, Math.min(2, level));
        showPage(PAGE_PUZZLES);
    }

    // Вызывается окном, когда меню снова показывается: открываем главную страницу.
    public void reset() {
        refreshSavedGameButton();
        showPage(PAGE_MAIN);
    }

    public void refreshSavedGameButton() {
        if (continueButton != null) {
            continueButton.setEnabled(listener.hasSavedGame());
        }
    }

    // ---------- Главная страница ----------
    private JComponent createMainPage() {
        JPanel page = column();

        JLabel title = new JLabel("Лиса и гуси");
        title.setFont(new Font(Font.SERIF, Font.BOLD, 44));
        title.setForeground(MenuStyle.ORANGE_DOWN);
        title.setAlignmentX(Component.CENTER_ALIGNMENT);
        page.add(title);
        page.add(Box.createVerticalStrut(4));

        BufferedImage picture = PieceImages.load("menu_picture.png");
        if (picture != null) {
            JLabel pictureLabel = new JLabel(new ImageIcon(MenuStyle.scaleToWidth(picture, 250)));
            pictureLabel.setAlignmentX(Component.CENTER_ALIGNMENT);
            page.add(pictureLabel);
        }
        page.add(Box.createVerticalStrut(12));

        mainFirstButton = bigButton("Играть", () -> showPage(PAGE_PLAY));
        MenuStyle.Button rules = bigButton("Правила игры", () -> showPage(PAGE_RULES));
        MenuStyle.Button exit = bigButton("Выход", listener::onExit);
        // Статистика и смена темы (день, вечер, зима): кнопки такой же ширины, как остальные.
        MenuStyle.Button stats = bigButton("Статистика", () -> showPage(PAGE_STATS));
        MenuStyle.Button achievements = bigButton("Достижения", () -> showPage(PAGE_ACH));
        MenuStyle.Button skins = bigButton("Наряды", () -> showPage(PAGE_SKINS));
        MenuStyle.Button[] buttons = {mainFirstButton, stats, achievements, rules, exit};
        for (int i = 0; i < buttons.length; i++) {
            MenuStyle.Button b = buttons[i];
            b.setPreferredSize(new Dimension(380, 46));
            b.setMaximumSize(new Dimension(380, 46));
            if (i == 3) {
                page.add(createThemeSelector());     // выбор темы стрелками или списком, перед «Правилами»
                page.add(Box.createVerticalStrut(8));
            }
            if (b == achievements) {
                // «Достижения» и «Наряды» делят одну строку.
                b.setPreferredSize(new Dimension(187, 46));
                b.setMaximumSize(new Dimension(187, 46));
                skins.setPreferredSize(new Dimension(187, 46));
                skins.setMaximumSize(new Dimension(187, 46));
                installKeys(skins);
                JPanel pair = new JPanel();
                pair.setOpaque(false);
                pair.setLayout(new BoxLayout(pair, BoxLayout.X_AXIS));
                pair.add(b);
                pair.add(Box.createHorizontalStrut(6));
                pair.add(skins);
                pair.setMaximumSize(new Dimension(380, 46));
                pair.setAlignmentX(Component.CENTER_ALIGNMENT);
                page.add(pair);
                page.add(Box.createVerticalStrut(8));
                installKeys(b);
                continue;
            }
            page.add(b);
            page.add(Box.createVerticalStrut(8));
            installKeys(b);
        }

        // Выключатели эффектов и звука: две узкие кнопки в одной строке.
        MenuStyle.Button effectsButton = bigButton(toggleText("Эффекты", Settings.isEffects()), null);
        effectsButton.addActionListener(e -> {
            Settings.setEffects(!Settings.isEffects());
            effectsButton.setText(toggleText("Эффекты", Settings.isEffects()));
            repaint();
        });
        MenuStyle.Button soundButton = bigButton("Громкость", () -> showPage(PAGE_VOLUME));
        MenuStyle.Button screenButton = bigButton(screenText(), null);
        screenButton.addActionListener(e -> {
            Settings.setFullscreen(!Settings.isFullscreen());
            screenButton.setText(screenText());
            listener.onToggleFullscreen();
        });
        for (MenuStyle.Button b : new MenuStyle.Button[]{effectsButton, soundButton, screenButton}) {
            b.setPreferredSize(new Dimension(122, 34));
            b.setMaximumSize(new Dimension(122, 34));
            b.setFont(MenuStyle.font(Font.BOLD, 13));
            installKeys(b);
        }
        JPanel toggles = new JPanel();
        toggles.setOpaque(false);
        toggles.setLayout(new BoxLayout(toggles, BoxLayout.X_AXIS));
        toggles.add(effectsButton);
        toggles.add(Box.createHorizontalStrut(6));
        toggles.add(Box.createHorizontalStrut(6));
        toggles.add(soundButton);
        toggles.add(Box.createHorizontalStrut(6));
        toggles.add(screenButton);
        toggles.setMaximumSize(new Dimension(380, 36));
        toggles.setAlignmentX(Component.CENTER_ALIGNMENT);
        page.add(toggles);
        page.add(Box.createVerticalStrut(6));

        JLabel tip = new JLabel("Стрелки и Enter — управление с клавиатуры");
        tip.setFont(MenuStyle.font(Font.ITALIC, 12));
        tip.setForeground(new Color(0x6B6256));
        tip.setAlignmentX(Component.CENTER_ALIGNMENT);
        page.add(tip);
        return page;
    }

    private static String screenText() {
        return Settings.isFullscreen() ? "Экран: полный" : "Экран: окно";
    }

    // Выбор темы: стрелки по бокам листают темы, средняя кнопка открывает список. Влево/вправо на ней тоже листают.
    private JComponent createThemeSelector() {
        MenuStyle.Button prev = bigButton("‹", null);
        MenuStyle.Button next = bigButton("›", null);
        MenuStyle.Button middle = bigButton(themeText(), null);
        prev.setFont(MenuStyle.font(Font.BOLD, 26));
        next.setFont(MenuStyle.font(Font.BOLD, 26));
        Runnable refresh = () -> {
            middle.setText(themeText());
            repaint();    // перерисовываем меню с новым фоном
        };
        prev.addActionListener(e -> {
            Settings.setTheme((Settings.getTheme() + Settings.THEME_NAMES.length - 1) % Settings.THEME_NAMES.length);
            refresh.run();
        });
        next.addActionListener(e -> {
            Settings.setTheme((Settings.getTheme() + 1) % Settings.THEME_NAMES.length);
            refresh.run();
        });
        middle.addActionListener(e -> {
            javax.swing.JPopupMenu popup = new javax.swing.JPopupMenu();
            for (int i = 0; i < Settings.THEME_NAMES.length; i++) {
                final int index = i;
                javax.swing.JMenuItem item = new javax.swing.JMenuItem(Settings.THEME_NAMES[i]);
                item.setFont(MenuStyle.font(index == Settings.getTheme() ? Font.BOLD : Font.PLAIN, 16));
                item.addActionListener(ev -> {
                    Settings.setTheme(index);
                    refresh.run();
                });
                popup.add(item);
            }
            popup.setPreferredSize(new Dimension(middle.getWidth(), 34 * Settings.THEME_NAMES.length + 6));
            popup.show(middle, 0, middle.getHeight());
        });
        for (MenuStyle.Button b : new MenuStyle.Button[]{prev, middle, next}) {
            installKeys(b);
        }
        bindKey(middle, KeyEvent.VK_LEFT, prev::doClick);
        bindKey(middle, KeyEvent.VK_RIGHT, next::doClick);
        prev.setPreferredSize(new Dimension(56, 46));
        prev.setMaximumSize(new Dimension(56, 46));
        next.setPreferredSize(new Dimension(56, 46));
        next.setMaximumSize(new Dimension(56, 46));
        middle.setPreferredSize(new Dimension(260, 46));
        middle.setMaximumSize(new Dimension(260, 46));
        JPanel row = new JPanel();
        row.setOpaque(false);
        row.setLayout(new BoxLayout(row, BoxLayout.X_AXIS));
        row.add(prev);
        row.add(Box.createHorizontalStrut(4));
        row.add(middle);
        row.add(Box.createHorizontalStrut(4));
        row.add(next);
        row.setMaximumSize(new Dimension(380, 46));
        row.setAlignmentX(Component.CENTER_ALIGNMENT);
        return row;
    }

    private static String themeText() {
        return "Тема: " + Settings.THEME_NAMES[Settings.getTheme()] + " ▾";
    }

    // ---------- Страница «Играть»: выбор режима ----------
    private JComponent createPlayPage() {
        JPanel page = column();
        page.add(Box.createVerticalGlue());
        page.add(pageTitle("Играть"));
        page.add(Box.createVerticalStrut(28));

        playFirstButton = bigButton("Против компьютера", () -> showPage(PAGE_COMPUTER));
        MenuStyle.Button human = bigButton("Против человека", () -> showPage(PAGE_TWO));
        MenuStyle.Button puzzles = bigButton("Задачи", () -> showPage(PAGE_PUZZLES));
        continueButton = bigButton("Продолжить сохранённую игру", listener::onLoadSavedGame);
        continueButton.setEnabled(listener.hasSavedGame());
        MenuStyle.Button back = bigButton("Назад", () -> showPage(PAGE_MAIN));

        String[] hints = {
            "Выберите сторону и сложность",
            "Два игрока за одним компьютером",
            "Расставленные позиции: найдите выигрышный ход"};
        MenuStyle.Button[] modes = {playFirstButton, human, puzzles};
        for (int i = 0; i < modes.length; i++) {
            page.add(modes[i]);
            page.add(Box.createVerticalStrut(5));
            page.add(hint(hints[i]));
            page.add(Box.createVerticalStrut(18));
            installKeys(modes[i]);
        }
        page.add(Box.createVerticalStrut(8));
        page.add(continueButton);
        page.add(hint("Продолжить последнюю сохранённую партию"));
        page.add(Box.createVerticalStrut(14));
        installKeys(continueButton);
        page.add(back);
        installKeys(back);
        page.add(Box.createVerticalGlue());
        return page;
    }

    // Подпись переключателя: «Эффекты: вкл».
    private static String toggleText(String name, boolean on) {
        return name + ": " + (on ? "вкл" : "выкл");
    }

    // ---------- Страница настроек игры против компьютера ----------
    private JComponent createComputerPage() {
        JPanel page = column();
        page.add(Box.createVerticalGlue());
        page.add(pageTitle("Игра против компьютера"));
        page.add(Box.createVerticalStrut(30));

        // За кого играем.
        page.add(sectionLabel("Вы играете за:"));
        page.add(Box.createVerticalStrut(8));
        sideHint = hint(SIDE_HINTS[0]);
        ButtonGroup sideGroup = new ButtonGroup();
        MenuStyle.Toggle geese = new MenuStyle.Toggle("Гуси", iconFrom(images.getGoose(30)));
        MenuStyle.Toggle fox = new MenuStyle.Toggle("Лиса", iconFrom(images.getFox(30)));
        geese.setSelected(true);
        sideGroup.add(geese);
        sideGroup.add(fox);
        geese.addActionListener(e -> {
            playAsGeese = true;
            setHint(sideHint, SIDE_HINTS[0]);
        });
        fox.addActionListener(e -> {
            playAsGeese = false;
            setHint(sideHint, SIDE_HINTS[1]);
        });
        page.add(buttonRow(geese, fox));
        page.add(Box.createVerticalStrut(6));
        page.add(sideHint);

        page.add(Box.createVerticalStrut(22));

        // Сложность.
        page.add(sectionLabel("Сложность:"));
        page.add(Box.createVerticalStrut(8));
        depthHint = hint(DEPTH_HINTS[depthIndex]);
        ButtonGroup depthGroup = new ButtonGroup();
        MenuStyle.Toggle[] levels = new MenuStyle.Toggle[3];
        for (int i = 0; i < 3; i++) {
            final int index = i;
            levels[i] = new MenuStyle.Toggle(DEPTH_NAMES[i], null);
            levels[i].setFont(MenuStyle.font(Font.BOLD, 16));
            depthGroup.add(levels[i]);
            levels[i].addActionListener(e -> {
                depthIndex = index;
                setHint(depthHint, DEPTH_HINTS[index]);
            });
        }
        levels[depthIndex].setSelected(true);
        page.add(buttonRow(levels));
        page.add(Box.createVerticalStrut(6));
        page.add(depthHint);

        page.add(Box.createVerticalStrut(30));
        computerStartButton = bigButton("Начать игру", () ->
                listener.onStart(playAsGeese, !playAsGeese, DEPTHS[depthIndex]));
        MenuStyle.Button back = bigButton("Назад", () -> showPage(PAGE_PLAY));
        page.add(computerStartButton);
        page.add(Box.createVerticalStrut(10));
        page.add(back);
        page.add(Box.createVerticalGlue());

        installKeys(geese);
        installKeys(fox);
        for (MenuStyle.Toggle level : levels) {
            installKeys(level);
        }
        installKeys(computerStartButton);
        installKeys(back);
        return page;
    }

    // ---------- Страница задач ----------
    private JComponent createPuzzlesPage() {
        JPanel page = column();
        page.add(Box.createVerticalGlue());
        page.add(pageTitle("Задачи"));
        page.add(Box.createVerticalStrut(6));
        page.add(hint("Готовая позиция и цель: запереть лису или съесть гусей за несколько ходов. "
                + "Ход отменить нельзя, подсказок нет."));
        page.add(Box.createVerticalStrut(10));

        // Уровни сложности.
        ButtonGroup levelGroup = new ButtonGroup();
        JPanel levelRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 8, 0));
        levelRow.setOpaque(false);
        for (int l = 0; l < 3; l++) {
            final int level = l;
            levelToggles[l] = new MenuStyle.Toggle(PuzzleBook.LEVEL_NAMES[l], null);
            levelToggles[l].setFont(MenuStyle.font(Font.BOLD, 14));
            levelToggles[l].setPreferredSize(new Dimension(136, 44));
            levelGroup.add(levelToggles[l]);
            levelToggles[l].addActionListener(e -> {
                puzzleLevel = level;
                refreshPuzzles();
            });
            levelRow.add(levelToggles[l]);
            installKeys(levelToggles[l]);
        }
        levelRow.setAlignmentX(Component.CENTER_ALIGNMENT);
        levelRow.setMaximumSize(new Dimension(470, 48));
        page.add(levelRow);
        page.add(Box.createVerticalStrut(10));

        // Сетка кнопок: четыре колонки.
        JPanel grid = new JPanel(new java.awt.GridLayout(0, 4, 8, 8));
        grid.setOpaque(false);
        for (int i = 0; i < PUZZLE_SLOTS; i++) {
            final int slot = i;
            puzzleButtons[i] = new PuzzleButton();
            puzzleButtons[i].addActionListener(e -> listener.onStartPuzzle(puzzleAt[slot]));
            grid.add(puzzleButtons[i]);
            installKeys(puzzleButtons[i]);
        }
        puzzlesFirstButton = puzzleButtons[0];
        grid.setAlignmentX(Component.CENTER_ALIGNMENT);
        grid.setMaximumSize(new Dimension(440, 6 * 54));
        page.add(grid);
        page.add(Box.createVerticalStrut(10));

        puzzleSummary = sectionLabel("");
        page.add(puzzleSummary);
        page.add(Box.createVerticalStrut(10));
        MenuStyle.Button back = bigButton("Назад", () -> showPage(PAGE_PLAY));
        page.add(back);
        installKeys(back);
        page.add(Box.createVerticalGlue());
        return page;
    }

    // Обновляет вкладки уровней, подписи кнопок задач и счётчик решённых.
    private void refreshPuzzles() {
        int total = 0;
        for (int l = 0; l < 3; l++) {
            int[] list = PuzzleBook.indicesOf(l);
            int done = 0;
            for (int i : list) {
                if (Settings.isPuzzleSolved(i)) {
                    done++;
                }
            }
            total += done;
            levelToggles[l].setText(PuzzleBook.LEVEL_NAMES[l] + " " + done + "/" + list.length);
        }
        levelToggles[puzzleLevel].setSelected(true);
        int[] shown = PuzzleBook.indicesOf(puzzleLevel);
        for (int k = 0; k < puzzleButtons.length; k++) {
            PuzzleButton b = puzzleButtons[k];
            if (k >= shown.length) {
                b.setVisible(false);
                continue;
            }
            b.setVisible(true);
            int index = shown[k];
            puzzleAt[k] = index;
            Puzzle puzzle = PuzzleBook.get(index);
            b.setSolved(Settings.isPuzzleSolved(index));
            b.setLines(String.valueOf(k + 1),
                    (puzzle.geeseHuman ? "Гуси" : "Лиса") + " · " + puzzle.movesLimit + " х.");
            b.setToolTipText(puzzle.title + ": " + puzzle.goalText());
        }
        puzzleSummary.setText("Решено: " + total + " из " + PuzzleBook.count());
    }

    // Кнопка задачи: обычная кнопка, но у решённой справа рисуется зелёная галочка.
    private static class PuzzleButton extends MenuStyle.Button {
        private boolean solved = false;

        PuzzleButton() {
            super("");
            setFont(MenuStyle.font(Font.BOLD, 15));
            setPreferredSize(new Dimension(100, 50));
        }

        private String top = "";
        private String sub = "";

        void setLines(String t, String s) {
            top = t;
            sub = s;
            repaint();
        }

        void setSolved(boolean value) {
            solved = value;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g0) {
            super.paintComponent(g0);
            Graphics2D t = (Graphics2D) g0.create();
            t.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            t.setColor(Color.WHITE);
            t.setFont(MenuStyle.font(Font.BOLD, 16));
            java.awt.FontMetrics fm = t.getFontMetrics();
            t.drawString(top, (getWidth() - fm.stringWidth(top)) / 2, 22);
            t.setFont(MenuStyle.font(Font.PLAIN, 11));
            fm = t.getFontMetrics();
            t.drawString(sub, (getWidth() - fm.stringWidth(sub)) / 2, 40);
            t.dispose();
            if (!solved) {
                return;
            }
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int x = getWidth() - 4 - 20;
            int y = 6;
            g.setColor(new Color(0x2E9E4F));
            g.fillOval(x, y, 15, 15);
            g.setColor(Color.WHITE);
            g.setStroke(new java.awt.BasicStroke(2.4f, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
            g.drawLine(x + 4, y + 9, x + 8, y + 13);     // галочка
            g.drawLine(x + 8, y + 13, x + 14, y + 5);
            g.dispose();
        }
    }

    // ---------- Страница партии двух игроков ----------
    private JComponent createTwoPlayersPage() {
        JPanel page = column();
        page.add(Box.createVerticalGlue());
        page.add(pageTitle("Два игрока"));
        page.add(Box.createVerticalStrut(10));
        page.add(hint("Один играет за гусей, другой за лису. Ходите по очереди за одним компьютером."));
        page.add(Box.createVerticalStrut(24));

        page.add(sectionLabel("Время на ход:"));
        page.add(Box.createVerticalStrut(8));
        turnIndex = 0;
        for (int i = 0; i < TURN_SECONDS.length; i++) {
            if (TURN_SECONDS[i] == Settings.getTurnSeconds()) {
                turnIndex = i;      // вспоминаем прошлый выбор
            }
        }
        turnHint = hint(TURN_HINTS[turnIndex]);
        ButtonGroup group = new ButtonGroup();
        turnToggles = new MenuStyle.Toggle[TURN_SECONDS.length];
        JPanel row = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 0));
        row.setOpaque(false);
        for (int i = 0; i < TURN_SECONDS.length; i++) {
            final int index = i;
            turnToggles[i] = new MenuStyle.Toggle(TURN_NAMES[i], null);
            turnToggles[i].setFont(MenuStyle.font(Font.BOLD, 15));
            turnToggles[i].setPreferredSize(new Dimension(i == 0 ? 140 : 90, 46));
            group.add(turnToggles[i]);
            turnToggles[i].addActionListener(e -> {
                turnIndex = index;
                setHint(turnHint, TURN_HINTS[index]);
            });
            row.add(turnToggles[i]);
            installKeys(turnToggles[i]);
        }
        turnToggles[turnIndex].setSelected(true);
        row.setAlignmentX(Component.CENTER_ALIGNMENT);
        row.setMaximumSize(new Dimension(520, 50));
        page.add(row);
        page.add(Box.createVerticalStrut(6));
        page.add(turnHint);
        page.add(Box.createVerticalStrut(30));

        twoStartButton = bigButton("Начать игру", () -> {
            Settings.setTurnSeconds(TURN_SECONDS[turnIndex]);
            listener.onStartTwoPlayers(TURN_SECONDS[turnIndex]);
        });
        MenuStyle.Button back = bigButton("Назад", () -> showPage(PAGE_PLAY));
        page.add(twoStartButton);
        page.add(Box.createVerticalStrut(10));
        page.add(back);
        page.add(Box.createVerticalGlue());
        installKeys(twoStartButton);
        installKeys(back);
        return page;
    }

    // ---------- Страница правил ----------
    private JComponent createRulesPage() {
        JPanel page = new JPanel(new BorderLayout());
        page.setOpaque(false);

        JScrollPane scroll = new JScrollPane(RulesPanel.createContent(images));
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getVerticalScrollBar().setUnitIncrement(18);
        rulesScrollBar = scroll.getVerticalScrollBar();
        page.add(scroll, BorderLayout.CENTER);

        rulesBackButton = bigButton("Назад", () -> showPage(PAGE_MAIN));
        rulesBackButton.setMaximumSize(new Dimension(260, 48));
        JPanel backRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, 8));
        backRow.setOpaque(false);
        backRow.add(rulesBackButton);
        // Почти незаметная ссылка на страницу «Секреты» (подсказки к достижениям).
        JLabel secrets = new JLabel("секреты");
        secrets.setFont(MenuStyle.font(Font.ITALIC, 11));
        secrets.setForeground(new Color(0xB3A88F));
        secrets.setBorder(BorderFactory.createEmptyBorder(0, 8, 4, 10));
        secrets.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
        secrets.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent e) {
                showPage(PAGE_GUIDE);
            }

            @Override
            public void mouseEntered(java.awt.event.MouseEvent e) {
                secrets.setForeground(MenuStyle.ORANGE_DOWN);
            }

            @Override
            public void mouseExited(java.awt.event.MouseEvent e) {
                secrets.setForeground(new Color(0xB3A88F));
            }
        });
        JPanel bottom = new JPanel(new BorderLayout());
        bottom.setOpaque(false);
        bottom.add(Box.createHorizontalStrut(70), BorderLayout.WEST);   // чтобы кнопка «Назад» осталась по центру
        bottom.add(backRow, BorderLayout.CENTER);
        JPanel east = new JPanel(new BorderLayout());
        east.setOpaque(false);
        east.setPreferredSize(new Dimension(70, 10));
        east.add(secrets, BorderLayout.SOUTH);
        bottom.add(east, BorderLayout.EAST);
        page.add(bottom, BorderLayout.SOUTH);

        // На странице правил стрелки и PageUp/PageDown прокручивают текст.
        bindScroll(page, KeyEvent.VK_UP, -40);
        bindScroll(page, KeyEvent.VK_DOWN, 40);
        bindScroll(page, KeyEvent.VK_PAGE_UP, -300);
        bindScroll(page, KeyEvent.VK_PAGE_DOWN, 300);
        bindKey(rulesBackButton, KeyEvent.VK_ENTER, rulesBackButton::doClick);
        return page;
    }

    // Привязывает клавишу к прокрутке текста правил.
    private void bindScroll(JComponent where, int key, int delta) {
        String name = "scroll" + key;
        where.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(key, 0), name);
        where.getActionMap().put(name, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                rulesScrollBar.setValue(rulesScrollBar.getValue() + delta);
            }
        });
    }

    // ---------- Помощники для сборки страниц ----------

    // Пустая страница: элементы друг под другом по центру.
    private JPanel column() {
        JPanel page = new JPanel();
        page.setLayout(new BoxLayout(page, BoxLayout.Y_AXIS));
        page.setOpaque(false);
        return page;
    }

    // Большая кнопка на всю ширину страницы (до 380 пикселей).
    private MenuStyle.Button bigButton(String text, Runnable action) {
        MenuStyle.Button b = new MenuStyle.Button(text);
        b.setPreferredSize(new Dimension(380, 50));
        b.setMaximumSize(new Dimension(380, 50));
        b.setAlignmentX(Component.CENTER_ALIGNMENT);
        if (action != null) {
            b.addActionListener(e -> action.run());
        }
        return b;
    }

    // Заголовок страницы.
    private JLabel pageTitle(String text) {
        JLabel label = new JLabel(text);
        label.setFont(new Font(Font.SERIF, Font.BOLD, 30));
        label.setForeground(MenuStyle.ORANGE_DOWN);
        label.setAlignmentX(Component.CENTER_ALIGNMENT);
        return label;
    }

    // Подпись перед группой кнопок.
    private JLabel sectionLabel(String text) {
        JLabel label = new JLabel(text);
        label.setFont(MenuStyle.font(Font.BOLD, 18));
        label.setForeground(MenuStyle.TEXT);
        label.setAlignmentX(Component.CENTER_ALIGNMENT);
        return label;
    }

    // Мелкая подсказка под кнопками (текст по центру, до двух строк; высота всегда одинаковая,
    // чтобы кнопки не прыгали при смене текста).
    private JLabel hint(String text) {
        JLabel label = RulesPanel.htmlLabel(hintHtml(text), 480, 0, 0, 40);
        label.setAlignmentX(Component.CENTER_ALIGNMENT);
        return label;
    }

    // Меняет текст подсказки.
    private void setHint(JLabel label, String text) {
        label.setText("<html>" + hintHtml(text) + "</html>");
    }

    private static String hintHtml(String text) {
        return "<div style='font-family:SansSerif;font-size:11pt;font-style:italic;color:#6B6256;text-align:center'>"
                + text + "</div>";
    }

    // Ряд кнопок-переключателей одинакового размера.
    private JComponent buttonRow(MenuStyle.Toggle... toggles) {
        JPanel row = new JPanel(new FlowLayout(FlowLayout.CENTER, 12, 0));
        row.setOpaque(false);
        for (MenuStyle.Toggle t : toggles) {
            t.setPreferredSize(new Dimension(toggles.length == 2 ? 160 : 120, 46));
            row.add(t);
        }
        row.setAlignmentX(Component.CENTER_ALIGNMENT);
        row.setMaximumSize(new Dimension(500, 50));
        return row;
    }

    // Делает значок из картинки (или null, если картинки нет).
    private static ImageIcon iconFrom(BufferedImage image) {
        return image == null ? null : new ImageIcon(image);
    }

    // ---------- Клавиатура ----------

    // Стрелки вверх и влево: к предыдущей кнопке, вниз и вправо: к следующей, Enter: нажать.
    private void installKeys(AbstractButton b) {
        bindKey(b, KeyEvent.VK_ENTER, b::doClick);
        bindKey(b, KeyEvent.VK_UP, b::transferFocusBackward);
        bindKey(b, KeyEvent.VK_LEFT, b::transferFocusBackward);
        bindKey(b, KeyEvent.VK_DOWN, b::transferFocus);
        bindKey(b, KeyEvent.VK_RIGHT, b::transferFocus);
    }

    // Привязывает клавишу к действию на кнопке.
    private void bindKey(JComponent where, int key, Runnable action) {
        String name = "menuKey" + key;
        where.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(key, 0), name);
        where.getActionMap().put(name, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                action.run();
            }
        });
    }
}
