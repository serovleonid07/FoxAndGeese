package frontend.ui;

import backend.bot.*;
import backend.core.*;
import backend.modes.*;
import backend.services.GameSaveService;
import frontend.achievements.*;
import frontend.effects.*;
import frontend.graphics.*;
import frontend.sound.*;
import frontend.themes.*;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.image.BufferedImage;
import javax.swing.JPanel;
import javax.swing.JComponent;
import javax.swing.ButtonGroup;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JDialog;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.KeyStroke;
import javax.swing.Timer;
import javax.swing.SwingWorker;
import javax.swing.JOptionPane;
import java.util.concurrent.ExecutionException;
import javax.swing.border.EmptyBorder;
import java.awt.event.KeyEvent;
import java.awt.Toolkit;

// Главное окно: поле, строка состояния и меню.
public class GameWindow extends JFrame {
    private static final int DEPTH_EASY = 3;
    private static final int DEPTH_MEDIUM = 5;
    private static final int DEPTH_HARD = 7;

    private static final int[] DEPTHS = {DEPTH_EASY, DEPTH_MEDIUM, DEPTH_HARD};

    private final GameController controller = new GameController();
    private final GameSaveService saveService = new GameSaveService();
    private final CursorSet cursors = new CursorSet();   // курсоры лисы и гуся
    private final BoardPanel boardPanel;
    private GamePanel gamePanel;
    private int shownHints = 0;                // подсказок показано в этой партии (для достижений)
    private int undoCount = 0;                 // отмен хода в этой партии
    private int startGeese = 0;
    private int hintsUsed = 0;                  // сколько подсказок уже взято в этой партии
    private static final int HINTS_PER_GAME = 3;
    private final Timer computerTimer;          // небольшая пауза перед запуском поиска
    private SwingWorker<GameController.ComputerTurn, Void> computerWorker;
    private int depth = DEPTH_MEDIUM;           // выбранный уровень сложности
    private int puzzleIndex = -1;               // номер текущей задачи (-1: идёт обычная партия)
    private static final int PUZZLE_DEPTH = 3;  // глубина поиска соперника в задачах

    // Таймер хода (только партия двух игроков).
    private int turnSeconds = 0;                // сколько секунд даётся на ход (0: без таймера)
    private long turnDeadline = 0;              // когда время выйдет (миллисекунды системных часов)
    private long turnKey = -1;                  // номер текущего хода: по нему видим, что ход сменился
    private long pausedLeft = -1;               // сколько оставалось, когда поставили на паузу (-1: не на паузе)
    private boolean timedOut = false;           // партия кончилась из-за времени
    private final TurnBar turnBar = new TurnBar();
    private final Timer turnTimer = new Timer(100, e -> turnTick());
    private boolean statsRecorded = false;      // записали ли уже итог партии в статистику
    private boolean resultShown = false;        // показали ли уже сообщение об окончании партии

    // Окно состоит из двух «карточек»: стартовое меню и сама игра. Показывается одна из них.
    private final CardLayout rootCards = new CardLayout();
    private final JPanel root = new JPanel(rootCards);
    private final MenuPanel menuPanel;
    private boolean lastGeeseHuman = true;      // с какими настройками началась последняя партия
    private boolean lastFoxHuman = false;

    public GameWindow() {
        super("Лиса и гуси");
        setDefaultCloseOperation(EXIT_ON_CLOSE);

        // Значок окна (в заголовке и на панели задач).
        BufferedImage icon = PieceImages.load("fox.png");
        if (icon != null) {
            setIconImage(icon);
        }

        // Карточка «игра»: поле на весь экран, поверх него прозрачные панели.
        boardPanel = new BoardPanel(controller, cursors, this::afterChange);
        boardPanel.setHintHandler(this::hint);
        turnBar.setVisible(false);
        gamePanel = new GamePanel(boardPanel, turnBar, new GamePanel.Actions() {
            @Override
            public void newGame(boolean geeseHuman, boolean foxHuman) {
                startNewGame(geeseHuman, foxHuman);
            }

            @Override
            public void setLevel(int value) {
                stopComputerTurn();
                depth = value;
                controller.setDepth(value);
                if (controller.isComputerTurn()) {
                    computerTimer.restart();
                }
            }

            @Override
            public int getLevel() {
                return depth;
            }

            @Override
            public boolean isPuzzle() {
                return puzzleIndex >= 0;
            }

            @Override
            public void restartPuzzle() {
                GameWindow.this.restartPuzzle();
            }

            @Override
            public void puzzleList() {
                showPuzzleList();
            }

            @Override
            public void undo() {
                GameWindow.this.undo();
            }

            @Override
            public boolean canUndo() {
                return controller.canUndo() && !isComputerBusy();
            }

            @Override
            public void hint() {
                GameWindow.this.hint();
            }

            @Override
            public int hintsLeft() {
                return Settings.isHintsUnlimited() ? -1 : Math.max(0, HINTS_PER_GAME - hintsUsed);
            }

            @Override
            public void info() {
                showInfo(0);
            }

            @Override
            public void saveGame() {
                GameWindow.this.saveGame();
            }

            @Override
            public void loadGame() {
                GameWindow.this.loadGame();
            }

            @Override
            public boolean canSaveGame() {
                return puzzleIndex < 0 && !controller.isGameOver()
                        && controller.getState().isFoxPlaced();
            }

            @Override
            public boolean canLoadGame() {
                return saveService.hasSave();
            }

            @Override
            public void volume() {
                VolumePanel.showDialog(GameWindow.this);
            }

            @Override
            public void toggleScreen() {
                Settings.setFullscreen(!Settings.isFullscreen());
                applyScreenMode();
            }

            @Override
            public void mainMenu() {
                showMenu();
            }

            @Override
            public void exitGame() {
                System.exit(0);
            }
        });
        bindGameKeys();

        // Карточка «меню».
        menuPanel = new MenuPanel(new MenuPanel.Listener() {
            @Override
            public void onStart(boolean geeseHuman, boolean foxHuman, int chosenDepth) {
                startFromMenu(geeseHuman, foxHuman, chosenDepth);
            }

            @Override
            public void onStartTwoPlayers(int seconds) {
                Settings.setTurnSeconds(seconds);
                startNewGame(true, true);
            }

            @Override
            public void onStartPuzzle(int index) {
                startPuzzle(index);
            }

            @Override
            public void onExit() {
                System.exit(0);
            }

            @Override
            public void onToggleFullscreen() {
                applyScreenMode();
            }

            @Override
            public boolean hasSavedGame() {
                return saveService.hasSave();
            }

            @Override
            public void onLoadSavedGame() {
                loadGame();
            }
        });

        root.add(menuPanel, "menu");
        root.add(gamePanel, "game");
        setContentPane(root);

        computerTimer = new Timer(300, e -> startComputerTurn());
        computerTimer.setRepeats(false);

        Settings.addThemeListener(old -> MenuStyle.retint(root, old));
        Achievements.syncPuzzles();
        pack();
        setLocationRelativeTo(null);
        applyScreenMode();       // по умолчанию полный экран, в настройках можно переключить на окно

        showMenu();   // при запуске показываем стартовое меню
    }

    // Полный экран (без рамки, поверх панели задач) или обычное окно на весь рабочий стол.
    private void applyScreenMode() {
        boolean full = Settings.isFullscreen();
        boolean wasVisible = isVisible();
        if (isUndecorated() != full) {
            dispose();                 // рамку можно менять только у скрытого окна
            setUndecorated(full);
        }
        if (full) {
            setExtendedState(JFrame.NORMAL);
            setBounds(java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice()
                    .getDefaultConfiguration().getBounds());
        } else {
            setBounds(java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds());
            setExtendedState(JFrame.MAXIMIZED_BOTH);
        }
        if (wasVisible) {
            setVisible(true);
        }
    }

    // Горячие клавиши игры (меню окна больше нет, всё в выезжающей панели).
    private void bindGameKeys() {
        int ctrl = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
        bindKey(KeyStroke.getKeyStroke(KeyEvent.VK_Z, ctrl), this::undo);
        bindKey(KeyStroke.getKeyStroke(KeyEvent.VK_S, ctrl), this::saveGame);
        bindKey(KeyStroke.getKeyStroke(KeyEvent.VK_O, ctrl), this::loadGame);
        bindKey(KeyStroke.getKeyStroke(KeyEvent.VK_M, ctrl), this::showMenu);
        bindKey(KeyStroke.getKeyStroke(KeyEvent.VK_F2, 0), () -> startNewGame(true, false));
        bindKey(KeyStroke.getKeyStroke(KeyEvent.VK_F3, 0), () -> startNewGame(false, true));
        bindKey(KeyStroke.getKeyStroke(KeyEvent.VK_F4, 0), () -> startNewGame(true, true));
        bindKey(KeyStroke.getKeyStroke(KeyEvent.VK_F5, 0), this::restartPuzzle);
        bindKey(KeyStroke.getKeyStroke(KeyEvent.VK_F1, 0), () -> showInfo(0));
    }

    private void bindKey(KeyStroke key, Runnable action) {
        String name = "game" + key;
        gamePanel.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(key, name);
        gamePanel.getActionMap().put(name, new javax.swing.AbstractAction() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e) {
                action.run();
            }
        });
    }

    // Подсказка: считаем только те, что реально показаны.
    private void hint() {
        if (controller.isGameOver() || !controller.isHumanTurn()) {
            return;
        }
        if (!Settings.isHintsUnlimited() && hintsUsed >= HINTS_PER_GAME) {
            return;
        }
        if (boardPanel.showHint()) {
            shownHints++;
            Achievements.add("hints_used", 1);
            if (!Settings.isHintsUnlimited()) {
                hintsUsed++;
            }
        }
        gamePanel.refreshButtons();
    }

    // ---------- Игровые действия ----------

    // Начинает новую партию.
    private void startNewGame(boolean geeseHuman, boolean foxHuman) {
        stopComputerTurn();
        lastGeeseHuman = geeseHuman;
        lastFoxHuman = foxHuman;
        puzzleIndex = -1;
        turnSeconds = (geeseHuman && foxHuman) ? Settings.getTurnSeconds() : 0;   // таймер только для двух людей
        turnKey = -1;
        pausedLeft = -1;
        timedOut = false;
        showGame();
        hintsUsed = 0;
        shownHints = 0;
        undoCount = 0;
        controller.newGame(geeseHuman, foxHuman, depth);
        startGeese = controller.getState().getGeeseCount();
        boardPanel.stopAnimation();
        boardPanel.clearSelection();
        resultShown = false;
        statsRecorded = false;
        boardPanel.repaint();
        afterChange();
    }

    // Начало партии из стартового меню: запоминаем выбранную сложность и стартуем.
    private void startFromMenu(boolean geeseHuman, boolean foxHuman, int chosenDepth) {
        depth = chosenDepth;
        controller.setDepth(chosenDepth);
        startNewGame(geeseHuman, foxHuman);
    }

    // ---------- Задачи ----------

    // Начинает задачу с номером index.
    private void startPuzzle(int index) {
        stopComputerTurn();
        puzzleIndex = index;
        Puzzle puzzle = PuzzleBook.get(index);
        lastGeeseHuman = puzzle.geeseHuman;
        lastFoxHuman = !puzzle.geeseHuman;
        turnSeconds = 0;                 // в задачах таймера нет
        turnKey = -1;
        pausedLeft = -1;
        timedOut = false;
        showGame();
        hintsUsed = 0;
        controller.newPuzzle(puzzle, PUZZLE_DEPTH);
        boardPanel.stopAnimation();
        boardPanel.clearSelection();
        resultShown = false;
        statsRecorded = false;
        boardPanel.repaint();
        afterChange();
    }

    // «Задача заново»: начинает ту же задачу сначала (если сейчас не задача, ничего не делает).
    private void restartPuzzle() {
        if (puzzleIndex >= 0) {
            startPuzzle(puzzleIndex);
        }
    }

    // Возвращает в меню, на страницу со списком задач.
    private void showPuzzleList() {
        showMenu();
        menuPanel.showPuzzles(puzzleIndex >= 0 ? PuzzleBook.get(puzzleIndex).level : 0);
    }

    // Окно после задачи: решена или нет, и что делать дальше.
    private void showPuzzleDialog() {
        boolean solved = controller.getPuzzleOutcome() == GameController.PUZZLE_SOLVED;
        boolean hasNext = PuzzleBook.next(puzzleIndex) >= 0;
        String[] options;
        String message;
        if (solved) {
            message = "Задача решена!";
            options = hasNext ? new String[]{"Следующая задача", "К списку задач"} : new String[]{"К списку задач"};
        } else {
            message = (controller.isPuzzleDeadEnd() ? "Этот ход не ведёт к цели: при лучшей защите соперника задачу уже не решить. " : "Не получилось. ")
                    + "Цель: " + controller.getPuzzle().goalText() + ".";
            options = new String[]{"Попробовать снова", "К списку задач"};
        }
        int choice = GameDialog.choose(this, solved ? "Отлично!" : "Задача не решена", message, options);
        if (choice < 0) {
            return;     // окно закрыли крестиком: остаёмся на доске
        }
        if (options[choice].equals("Следующая задача")) {
            startPuzzle(PuzzleBook.next(puzzleIndex));
        } else if (options[choice].equals("Попробовать снова")) {
            startPuzzle(puzzleIndex);
        } else {
            showPuzzleList();
        }
    }

    // ---------- Таймер хода ----------

    // Вызывается после каждого изменения: включает таймер, если ход перешёл к другому игроку.
    private void updateTurnTimer() {
        boolean timed = turnSeconds > 0 && puzzleIndex < 0 && lastGeeseHuman && lastFoxHuman;
        gamePanel.setTimerVisible(timed);
        if (!timed || controller.isGameOver()) {
            turnTimer.stop();
            return;
        }
        // Номер хода: если он изменился, начинаем отсчёт заново.
        long key = controller.getMoveCount() * 4L + controller.getActivePlayer() * 2L
                + (controller.needFoxPlacement() ? 1 : 0);
        if (key != turnKey) {
            turnKey = key;
            turnDeadline = System.currentTimeMillis() + turnSeconds * 1000L;
        }
        if (pausedLeft < 0 && !turnTimer.isRunning()) {
            turnTimer.start();
        }
        turnBar.setTime(turnDeadline - System.currentTimeMillis(), turnSeconds * 1000L);
    }

    // Вызывается таймером каждые 0,1 с: обновляет полоску, а когда время вышло, объявляет проигрыш.
    private void turnTick() {
        long left = turnDeadline - System.currentTimeMillis();
        turnBar.setTime(left, turnSeconds * 1000L);
        if (left <= 0) {
            turnTimer.stop();
            timedOut = true;
            controller.endByTimeout(controller.getActivePlayer());   // проиграл тот, чей ход
            boardPanel.clearSelection();
            boardPanel.repaint();
            afterChange();
        }
    }

    // Пауза таймера (когда открыли окно статистики, правил и т.п.).
    private void pauseTurnTimer() {
        if (turnTimer.isRunning()) {
            pausedLeft = Math.max(1, turnDeadline - System.currentTimeMillis());
            turnTimer.stop();
        }
    }

    // Продолжение таймера после паузы: время идёт с того места, где остановились.
    private void resumeTurnTimer() {
        if (pausedLeft >= 0) {
            turnDeadline = System.currentTimeMillis() + pausedLeft;
            pausedLeft = -1;
            if (!controller.isGameOver()) {
                turnTimer.start();
            }
        }
    }

    // Показывает стартовое меню. Партия, которая шла, просто остаётся позади.
    private void showMenu() {
        stopComputerTurn();
        turnTimer.stop();
        pausedLeft = -1;
        setCursor(Cursor.getDefaultCursor());
        rootCards.show(root, "menu");
        menuPanel.reset();
        getRootPane().revalidate();
        repaint();
    }

    // Показывает игру (поле и меню окна).
    private void showGame() {
        rootCards.show(root, "game");
        gamePanel.closeMenu();
        getRootPane().revalidate();
        boardPanel.requestFocusInWindow();
    }

    // Окно «Справка и статистика»: вкладки правила, управление и статистика. Партия на это время стоит.
    private void showInfo(int tab) {
        stopComputerTurn();
        pauseTurnTimer();
        gamePanel.closeMenu();
        PieceImages images = new PieceImages();
        java.awt.CardLayout cards = new java.awt.CardLayout();
        JPanel pages = new JPanel(cards);
        pages.setOpaque(false);
        javax.swing.JScrollPane rules = new javax.swing.JScrollPane(RulesPanel.createContent(images));
        rules.setBorder(null);
        rules.setOpaque(false);
        rules.getViewport().setOpaque(false);
        rules.getVerticalScrollBar().setUnitIncrement(18);
        pages.add(rules, "rules");
        javax.swing.JTextArea controls = new javax.swing.JTextArea(CONTROLS_TEXT);
        controls.setEditable(false);
        controls.setOpaque(false);
        controls.setFont(MenuStyle.font(Font.PLAIN, 16));
        controls.setForeground(MenuStyle.TEXT);
        controls.setBorder(new EmptyBorder(14, 22, 14, 22));
        pages.add(controls, "controls");
        JDialog[] holder = new JDialog[1];
        StatsPanel stats = new StatsPanel(() -> holder[0].dispose());
        pages.add(stats, "stats");

        String[] names = {"Правила", "Управление", "Статистика"};
        String[] keys = {"rules", "controls", "stats"};
        JPanel tabs = new JPanel(new java.awt.GridLayout(1, 3, 6, 0));
        tabs.setOpaque(false);
        javax.swing.ButtonGroup group = new javax.swing.ButtonGroup();
        for (int i = 0; i < 3; i++) {
            final int index = i;
            MenuStyle.Toggle t = new MenuStyle.Toggle(names[i], null);
            t.setFont(MenuStyle.font(Font.BOLD, 15));
            t.setPreferredSize(new java.awt.Dimension(150, 40));
            t.addActionListener(e -> {
                cards.show(pages, keys[index]);
                if (index == 2) {
                    stats.refresh();
                }
            });
            GameDialog.installKeys(t);
            group.add(t);
            tabs.add(t);
            if (i == tab) {
                t.setSelected(true);
            }
        }
        JPanel content = new JPanel(new BorderLayout(0, 8));
        content.setOpaque(false);
        content.add(tabs, BorderLayout.NORTH);
        content.add(pages, BorderLayout.CENTER);
        cards.show(pages, keys[tab]);
        if (tab == 2) {
            stats.refresh();
        }
        holder[0] = GameDialog.create(this, "Справка и статистика", content, 640, 700);
        holder[0].setVisible(true);
        resumeTurnTimer();
        boardPanel.requestFocusInWindow();
        if (controller.isComputerTurn() && !controller.isGameOver()) {
            computerTimer.restart();
        }
    }

    // Сохраняет текущую обычную партию.
    private void saveGame() {
        if (puzzleIndex >= 0 || controller.isGameOver() || !controller.getState().isFoxPlaced()) {
            JOptionPane.showMessageDialog(this, "Сохранить можно только текущую обычную партию.",
                    "Сохранение", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        try {
            saveService.save(controller.getState(),
                    controller.isHuman(GameRules.PLAYER_GEESE),
                    controller.isHuman(GameRules.PLAYER_FOX), depth);
            gamePanel.refreshButtons();
            menuPanel.refreshSavedGameButton();
            JOptionPane.showMessageDialog(this,
                    "Партия сохранена. История отмены ходов не сохраняется.",
                    "Сохранение", JOptionPane.INFORMATION_MESSAGE);
        } catch (java.io.IOException | IllegalArgumentException ex) {
            JOptionPane.showMessageDialog(this, "Не удалось сохранить партию: " + ex.getMessage(),
                    "Ошибка сохранения", JOptionPane.ERROR_MESSAGE);
        }
    }

    // Загружает последнюю сохранённую обычную партию.
    private void loadGame() {
        if (!saveService.hasSave()) {
            JOptionPane.showMessageDialog(this, "Сохранённой партии пока нет.",
                    "Загрузка", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        try {
            GameSaveService.SaveData saved = saveService.load();
            stopComputerTurn();
            turnTimer.stop();
            controller.restoreSavedGame(saved.getRows(), saved.getCurrentPlayer(), saved.getMoveCount(),
                    saved.isGeeseHuman(), saved.isFoxHuman(), saved.getDepth());

            depth = saved.getDepth();
            lastGeeseHuman = saved.isGeeseHuman();
            lastFoxHuman = saved.isFoxHuman();
            puzzleIndex = -1;
            turnSeconds = (lastGeeseHuman && lastFoxHuman) ? Settings.getTurnSeconds() : 0;
            turnKey = -1;
            pausedLeft = -1;
            timedOut = false;
            hintsUsed = 0;
            shownHints = 0;
            undoCount = 0;
            startGeese = GameRules.GEESE_AT_START;
            resultShown = false;
            statsRecorded = false;

            boardPanel.stopAnimation();
            boardPanel.clearSelection();
            boardPanel.repaint();
            showGame();
            menuPanel.refreshSavedGameButton();
            JOptionPane.showMessageDialog(this,
                    "Партия загружена. История отмены ходов начинается заново.",
                    "Загрузка", JOptionPane.INFORMATION_MESSAGE);
            afterChange();
        } catch (java.io.IOException | IllegalArgumentException ex) {
            JOptionPane.showMessageDialog(this, "Не удалось загрузить партию: " + ex.getMessage(),
                    "Ошибка загрузки", JOptionPane.ERROR_MESSAGE);
        }
    }

    // Отменяет ход.
    private void undo() {
        if (controller.canUndo() && !isComputerBusy()) {
            controller.undo();
            undoCount++;
            Achievements.add("undo_used", 1);
            timedOut = false;
            boardPanel.stopAnimation();
            boardPanel.clearSelection();
            resultShown = false;
            boardPanel.repaint();
            afterChange();
        }
    }

    // Вызывается после любого изменения: обновляет строку состояния и запускает компьютер, если его ход.
    private void afterChange() {
        updateTurnTimer();
        updateStatus();
        gamePanel.refreshButtons();
        updateCursor();
        if (controller.isComputerTurn()) {
            if (computerWorker == null) {
                computerTimer.restart();
            }
        } else if (controller.isGameOver() && !resultShown) {
            resultShown = true;
            recordStats();
            // Окно с итогом показываем чуть позже, чтобы успела закончиться анимация последнего хода.
            Timer later = new Timer(500, e -> showResultDialog());
            later.setRepeats(false);
            later.start();
        }
    }

    // Окно «Игра окончена» с выбором: сыграть снова или в главное меню.
    private void showResultDialog() {
        if (!controller.isGameOver()) {
            return;   // за это время успели начать новую игру или отменить ход
        }
        if (puzzleIndex >= 0) {
            showPuzzleDialog();
            return;
        }
        String[] options = {"Играть снова", "В главное меню"};
        int choice = GameDialog.choose(this, "Игра окончена", resultText(), options);
        if (choice == 0) {
            startNewGame(lastGeeseHuman, lastFoxHuman);
        } else if (choice == 1) {
            showMenu();
        }
    }

    // Записывает итог партии в статистику (отдельно: человек против компьютера и два человека).
    // Сложность берём ту, что выбрана сейчас.
    private void recordStats() {
        if (statsRecorded) {
            return;
        }
        statsRecorded = true;
        if (puzzleIndex >= 0) {        // задача: запоминаем только решённые
            if (controller.getPuzzleOutcome() == GameController.PUZZLE_SOLVED) {
                Settings.setPuzzleSolved(puzzleIndex);
                Achievements.addBit("puzzles", puzzleIndex);
                Achievements.addBit("puzzles_l" + PuzzleBook.get(puzzleIndex).level, PuzzleBook.positionInLevel(puzzleIndex));
            }
            return;
        }
        int result = controller.getResult();
        if (lastGeeseHuman && lastFoxHuman) {         // два человека
            Achievements.add("hh_games", 1);
            if (result == GameRules.RESULT_GEESE_WIN) {
                Settings.addHumanResult(Settings.HH_GEESE);
            } else if (result == GameRules.RESULT_FOX_WINS) {
                Settings.addHumanResult(Settings.HH_FOX);
            } else {
                Settings.addHumanResult(Settings.HH_DRAW);
            }
            return;
        }
        int humanWinResult = lastGeeseHuman ? GameRules.RESULT_GEESE_WIN : GameRules.RESULT_FOX_WINS;
        int kind;
        if (result == humanWinResult) {
            kind = Settings.WIN;
        } else if (result == GameRules.RESULT_DRAW) {
            kind = Settings.DRAW;
        } else {
            kind = Settings.LOSS;
        }
        int level = 1;
        for (int i = 0; i < DEPTHS.length; i++) {
            if (DEPTHS[i] == depth) {
                level = i;
            }
        }
        Settings.addResult(level, kind);
        Achievements.onGameResult(lastGeeseHuman, level, kind, undoCount, shownHints,
                controller.getState().getGeeseCount() >= startGeese, controller.getMoveCount());
    }

    // Ставит курсор персонажа на всё окно (кроме поля, у поля свой курсор: см. BoardPanel.updateCursor).
    private void updateCursor() {
        int kind = controller.isComputerTurn() ? CursorSet.BUSY : CursorSet.NORMAL;
        setCursor(cursors.get(controller.getCursorPlayer(), kind));
        boardPanel.updateCursor();
    }

    // Проверяет, занят ли компьютер: ожидает запуска или уже считает ход.
    private boolean isComputerBusy() {
        return computerTimer.isRunning() || computerWorker != null;
    }

    // Останавливает ожидание и отменяет устаревший поиск.
    // Сам поиск работает только с копией позиции, поэтому его безопасно прервать логически.
    private void stopComputerTurn() {
        computerTimer.stop();
        SwingWorker<GameController.ComputerTurn, Void> oldWorker = computerWorker;
        computerWorker = null;
        if (oldWorker != null) {
            oldWorker.cancel(true);
        }
    }

    // Создаёт снимок позиции в EDT, а затем передаёт долгий расчёт в отдельный поток.
    private void startComputerTurn() {
        if (!controller.isComputerTurn() || computerWorker != null) {
            return;
        }
        GameController.ComputerTurnRequest request = controller.createComputerTurnRequest();
        if (request == null) {
            return;
        }
        int movesBefore = controller.getMoveCount();

        SwingWorker<GameController.ComputerTurn, Void> worker = new SwingWorker<>() {
            @Override
            protected GameController.ComputerTurn doInBackground() {
                return GameController.calculateComputerTurn(request);
            }

            @Override
            protected void done() {
                if (computerWorker != this) {
                    return;
                }
                computerWorker = null;
                if (isCancelled()) {
                    gamePanel.refreshButtons();
                    return;
                }
                try {
                    boolean changed = controller.applyComputerTurn(get());
                    if (changed && controller.getMoveCount() > movesBefore) {
                        boardPanel.animateLastMove();
                    }
                    boardPanel.repaint();
                    afterChange();
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException ex) {
                    Throwable cause = ex.getCause();
                    String message = cause == null ? ex.getMessage() : cause.getMessage();
                    JOptionPane.showMessageDialog(GameWindow.this,
                            "Не удалось выполнить ход компьютера: " + message,
                            "Ошибка", JOptionPane.ERROR_MESSAGE);
                    updateStatus();
                    gamePanel.refreshButtons();
                    updateCursor();
                }
            }
        };

        computerWorker = worker;
        gamePanel.refreshButtons();
        worker.execute();
    }

    // ---------- Тексты ----------

    // Обновляет сведения о партии (панель справа).
    private void updateStatus() {
        if (controller.isPuzzle()) {
            updatePuzzleStatus();
            return;
        }
        GameState state = controller.getState();
        String head;
        if (controller.isGameOver()) {
            head = resultText();
        } else if (controller.needFoxPlacement()) {
            head = controller.isHumanTurn() ? "Поставьте лису на свободную клетку" : "Компьютер ставит лису...";
        } else {
            boolean foxTurn = state.getCurrentPlayer() == GameRules.PLAYER_FOX;
            head = (foxTurn ? "Ход лисы" : "Ход гусей") + (controller.isHumanTurn() ? "" : " (компьютер думает...)");
        }
        String last = controller.getLastMove() != null ? "Последний ход: " + controller.getLastMove() : "";
        gamePanel.setInfo(head, "Гусей: " + state.getGeeseCount() + " из " + GameRules.GEESE_AT_START,
                "Ходов: " + controller.getMoveCount(), last);
    }

    // Сведения в режиме задач.
    private void updatePuzzleStatus() {
        Puzzle puzzle = controller.getPuzzle();
        int level = puzzle.level;
        String where = PuzzleBook.positionInLevel(puzzleIndex) + 1 + " из " + PuzzleBook.indicesOf(level).length
                + " (" + PuzzleBook.LEVEL_NAMES[level].toLowerCase() + ")";
        String head = "Задача " + where;
        int outcome = controller.getPuzzleOutcome();
        if (outcome == GameController.PUZZLE_SOLVED) {
            gamePanel.setInfo("Задача " + (PuzzleBook.positionInLevel(puzzleIndex) + 1) + " решена!", puzzle.goalText());
        } else if (outcome == GameController.PUZZLE_FAILED) {
            gamePanel.setInfo(head, puzzle.goalText(), "Не получилось (F5: заново)");
        } else {
            String eaten = puzzle.geeseHuman ? "" : "Съедено: " + controller.getPuzzleCaptures() + " из " + puzzle.captureGoal;
            gamePanel.setInfo(head, puzzle.goalText(), eaten, "Осталось ходов: " + controller.getPuzzleMovesLeft()
                    + (controller.isComputerTurn() ? " (соперник думает...)" : ""));
        }
    }

    // Текст о результате партии.
    private String resultText() {
        int result = controller.getResult();
        if (timedOut) {
            return "Время вышло! " + (result == GameRules.RESULT_FOX_WINS ? "Победила лиса." : "Победили гуси.");
        }
        if (result == GameRules.RESULT_FOX_WINS) {
            return "Победила лиса!";
        }
        if (result == GameRules.RESULT_GEESE_WIN) {
            return "Победили гуси! Лиса заперта.";
        }
        return "Ничья (достигнут предел в " + GameRules.MAX_MOVES + " ходов).";
    }

    private static final String CONTROLS_TEXT = "Мышь: щёлкните по своей фишке, затем по зелёной точке (шаг)\n"
            + "или красному кольцу (прыжок со взятием).\n\n"
            + "Клавиатура:\n"
            + "  стрелки — двигать синий курсор по полю\n"
            + "  Enter или пробел — выбрать фишку / сделать ход\n"
            + "  H — подсказка (компьютер советует ход)\n"
            + "  Esc — снять выбор / закрыть панель\n"
            + "  F10 — открыть меню (три палочки)\n"
            + "  Ctrl+Z — отменить ход\n"
            + "  Ctrl+S — сохранить партию, Ctrl+O — загрузить\n"
            + "  F2 / F3 / F4 — новая игра (за гусей / за лису / два игрока)\n"
            + "  F5 — начать задачу заново\n"
            + "  F1 — справка";
}
