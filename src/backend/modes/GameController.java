package backend.modes;

import backend.bot.AiPlayer;
import backend.core.*;
// Контроллер игры: связывает правила (GameState), компьютерного игрока (AiPlayer)
// и интерфейс. Здесь нет графики, поэтому его можно проверять без окна.
// Интерфейс только вызывает методы этого класса и рисует то, что он вернул.
public class GameController {
    private GameState state;                       // текущее состояние партии
    private final AiPlayer ai = new AiPlayer();    // компьютерный игрок
    private final boolean[] isHuman = new boolean[2];  // isHuman[игрок]: true, если играет человек
    private int aiDepth = 5;                       // глубина поиска компьютера

    // Стек сыгранных ходов (для отмены хода). Размер с запасом.
    private final Move[] moveStack = new Move[GameRules.MAX_MOVES + 10];
    private int stackSize = 0;

    private int result = GameRules.RESULT_NONE;    // результат партии
    private Move lastMove = null;                  // последний сделанный ход (для подсветки)
    private final MoveList tempMoves = new MoveList();  // рабочий список ходов

    // ---------- Режим «Задачи» ----------
    public static final int PUZZLE_RUNNING = 0;    // задача решается
    public static final int PUZZLE_SOLVED = 1;     // задача решена
    public static final int PUZZLE_FAILED = 2;     // задача не решена (ходы кончились или всё потеряно)

    private Puzzle puzzle = null;                  // текущая задача (null, если играем обычную партию)
    private int puzzleOutcome = PUZZLE_RUNNING;    // чем кончилась задача
    private int puzzleMoves = 0;                   // сколько ходов уже сделал человек
    private final PuzzleSolver solver = new PuzzleSolver();   // точная защита соперника и проверка «решение ещё есть»
    private boolean puzzleDeadEnd = false;         // задача прервана: после хода решения уже нет
    private int puzzleCaptures = 0;                // сколько гусей съела лиса (ходы человека)
    private long gameVersion = 0;                  // меняется при смене партии или параметров поиска

    // Снимок данных, необходимых для расчёта хода вне Swing-потока.
    public static final class ComputerTurnRequest {
        private final GameState state;
        private final AiPlayer searchAi;
        private final Puzzle puzzle;
        private final int puzzleMoves;
        private final int puzzleCaptures;
        private final int depth;
        private final long gameVersion;
        private final long expectedHash;
        private final int expectedMoveCount;
        private final int expectedPlayer;

        private ComputerTurnRequest(GameState state, AiPlayer searchAi, Puzzle puzzle,
                                    int puzzleMoves, int puzzleCaptures, int depth,
                                    long gameVersion, long expectedHash,
                                    int expectedMoveCount, int expectedPlayer) {
            this.state = state;
            this.searchAi = searchAi;
            this.puzzle = puzzle;
            this.puzzleMoves = puzzleMoves;
            this.puzzleCaptures = puzzleCaptures;
            this.depth = depth;
            this.gameVersion = gameVersion;
            this.expectedHash = expectedHash;
            this.expectedMoveCount = expectedMoveCount;
            this.expectedPlayer = expectedPlayer;
        }
    }

    // Готовый результат поиска. Его можно применить только к той же позиции и партии.
    public static final class ComputerTurn {
        private final boolean foxPlacement;
        private final int foxRow;
        private final int foxCol;
        private final Move move;
        private final long gameVersion;
        private final long expectedHash;
        private final int expectedMoveCount;
        private final int expectedPlayer;
        private final int expectedDepth;

        private ComputerTurn(boolean foxPlacement, int foxRow, int foxCol, Move move,
                             ComputerTurnRequest request) {
            this.foxPlacement = foxPlacement;
            this.foxRow = foxRow;
            this.foxCol = foxCol;
            this.move = move;
            this.gameVersion = request.gameVersion;
            this.expectedHash = request.expectedHash;
            this.expectedMoveCount = request.expectedMoveCount;
            this.expectedPlayer = request.expectedPlayer;
            this.expectedDepth = request.depth;
        }
    }

    public GameController() {
        newGame(true, false, 5);
    }

    // Начинает новую партию.
    // geeseHuman: true, если за гусей играет человек. foxHuman: true, если за лису играет человек.
    // depth: глубина поиска компьютера (чем больше, тем он сильнее, но медленнее).
    public void newGame(boolean geeseHuman, boolean foxHuman, int depth) {
        gameVersion++;
        state = new GameState();
        isHuman[GameRules.PLAYER_GEESE] = geeseHuman;
        isHuman[GameRules.PLAYER_FOX] = foxHuman;
        aiDepth = depth;
        stackSize = 0;
        result = GameRules.RESULT_NONE;
        lastMove = null;
        puzzle = null;
        puzzleOutcome = PUZZLE_RUNNING;
        ai.forgetHistory();
    }

    // Начинает задачу. Человек играет за ту сторону, которой дана задача, соперника ведёт компьютер.
    public void newPuzzle(Puzzle task, int depth) {
        gameVersion++;
        state = task.createState();
        isHuman[GameRules.PLAYER_GEESE] = task.geeseHuman;
        isHuman[GameRules.PLAYER_FOX] = !task.geeseHuman;
        aiDepth = depth;
        stackSize = 0;
        result = GameRules.RESULT_NONE;
        lastMove = null;
        puzzle = task;
        puzzleOutcome = PUZZLE_RUNNING;
        puzzleMoves = 0;
        puzzleCaptures = 0;
        puzzleDeadEnd = false;
        solver.reset();
        ai.forgetHistory();
    }

    public boolean isPuzzle() { return puzzle != null; }
    public Puzzle getPuzzle() { return puzzle; }
    public int getPuzzleOutcome() { return puzzleOutcome; }
    public boolean isPuzzleDeadEnd() { return puzzleDeadEnd; }
    public int getPuzzleCaptures() { return puzzleCaptures; }

    // Сколько ходов ещё осталось у человека.
    public int getPuzzleMovesLeft() {
        return puzzle == null ? 0 : Math.max(0, puzzle.movesLimit - puzzleMoves);
    }

    // Конец партии по времени: проиграл тот, чей ход (loser: PLAYER_GEESE или PLAYER_FOX).
    public void endByTimeout(int loser) {
        gameVersion++;
        result = loser == GameRules.PLAYER_FOX ? GameRules.RESULT_GEESE_WIN : GameRules.RESULT_FOX_WINS;
    }

    // Меняет глубину поиска во время игры.
    public void setDepth(int depth) {
        if (aiDepth != depth) {
            aiDepth = depth;
            gameVersion++;
        }
    }

    public int getDepth() {
        return aiDepth;
    }

    // ---------- Чей сейчас ход ----------

    // Возвращает, кто сейчас действует: пока лису не поставили — игрок-лиса, потом по очереди.
    public int getActivePlayer() {
        if (!state.isFoxPlaced()) {
            return GameRules.PLAYER_FOX;
        }
        return state.getCurrentPlayer();
    }

    public boolean isGameOver() {
        return result != GameRules.RESULT_NONE || puzzleOutcome != PUZZLE_RUNNING;
    }

    // Сейчас ход человека?
    public boolean isHumanTurn() {
        return !isGameOver() && isHuman[getActivePlayer()];
    }

    // Сейчас ход компьютера?
    public boolean isComputerTurn() {
        return !isGameOver() && !isHuman[getActivePlayer()];
    }

    // Играет ли за этого игрока (PLAYER_FOX или PLAYER_GEESE) человек?
    public boolean isHuman(int player) {
        return isHuman[player];
    }

    // Чей курсор показывать. Если человек один, то курсор его персонажа.
    // Если играют двое, то курсор того, чей сейчас ход.
    public int getCursorPlayer() {
        boolean geeseHuman = isHuman[GameRules.PLAYER_GEESE];
        boolean foxHuman = isHuman[GameRules.PLAYER_FOX];
        if (geeseHuman && !foxHuman) {
            return GameRules.PLAYER_GEESE;
        }
        if (foxHuman && !geeseHuman) {
            return GameRules.PLAYER_FOX;
        }
        return getActivePlayer();
    }

    // Нужно ли сейчас выбрать стартовую клетку лисы?
    public boolean needFoxPlacement() {
        return !state.isFoxPlaced();
    }

    // Восстанавливает обычную сохранённую партию. История отмены начинает собираться заново.
    public void restoreSavedGame(String[] rows, int player, int moveCount,
                                 boolean geeseHuman, boolean foxHuman, int depth) {
        GameState restored = GameState.fromRows(rows, player, moveCount);
        if (!restored.isFoxPlaced()) {
            throw new IllegalArgumentException("В сохранённой партии не найдена лиса");
        }
        gameVersion++;
        state = restored;
        isHuman[GameRules.PLAYER_GEESE] = geeseHuman;
        isHuman[GameRules.PLAYER_FOX] = foxHuman;
        aiDepth = depth;
        stackSize = 0;
        result = GameRules.RESULT_NONE;
        lastMove = null;
        puzzle = null;
        puzzleOutcome = PUZZLE_RUNNING;
        puzzleMoves = 0;
        puzzleCaptures = 0;
        puzzleDeadEnd = false;
        solver.reset();
        ai.forgetHistory();
        updateResult();
    }

    // ---------- Действия человека ----------

    // Ставит лису в клетку (row, col). Возвращает true, если получилось.
    public boolean tryPlaceFox(int row, int col) {
        if (!isHumanTurn() || state.isFoxPlaced()) {
            return false;
        }
        Board board = state.getBoard();
        if (!board.isInside(row, col) || board.get(row, col) != GameRules.EMPTY) {
            return false;
        }
        state.placeFox(row, col);
        gameVersion++;
        updateResult();
        return true;
    }

    // Пытается сделать ход из (fromRow, fromCol) в (toRow, toCol).
    // Ход выполняется, только если он есть в списке допустимых. Возвращает true, если ход сделан.
    public boolean tryMove(int fromRow, int fromCol, int toRow, int toCol) {
        if (!isHumanTurn() || !state.isFoxPlaced()) {
            return false;
        }
        MoveGenerator.getMoves(state, tempMoves);
        for (int i = 0; i < tempMoves.size(); i++) {
            Move move = tempMoves.get(i);
            if (move.fromRow == fromRow && move.fromCol == fromCol
                    && move.toRow == toRow && move.toCol == toCol) {
                applyMove(move);
                return true;
            }
        }
        return false;
    }

    // Записывает в out все допустимые ходы фишки из клетки (row, col). Нужно для подсветки.
    public void getMovesFrom(int row, int col, MoveList out) {
        out.clear();
        if (isGameOver() || !state.isFoxPlaced()) {
            return;
        }
        MoveList all = new MoveList();
        MoveGenerator.getMoves(state, all);
        for (int i = 0; i < all.size(); i++) {
            Move move = all.get(i);
            if (move.fromRow == row && move.fromCol == col) {
                out.add(move);
            }
        }
    }

    // ---------- Действия компьютера ----------

    // Создаёт независимый снимок позиции. Этот метод вызывается в Swing-потоке.
    public ComputerTurnRequest createComputerTurnRequest() {
        if (!isComputerTurn()) {
            return null;
        }
        return new ComputerTurnRequest(state.copy(), ai.copyForSearch(), puzzle,
                puzzleMoves, puzzleCaptures, aiDepth, gameVersion,
                state.getHash(), state.getMoveCount(), getActivePlayer());
    }

    // Долгий поиск выполняется на переданном снимке и не обращается к текущей партии.
    // Метод можно безопасно запускать в SwingWorker.
    public static ComputerTurn calculateComputerTurn(ComputerTurnRequest request) {
        if (request == null) {
            return null;
        }
        GameState searchState = request.state;
        if (!searchState.isFoxPlaced()) {
            int[] cell = request.searchAi.chooseFoxStart(searchState, Math.min(request.depth, 5));
            if (cell == null || cell.length < 2 || cell[0] < 0 || cell[1] < 0) {
                return null;
            }
            return new ComputerTurn(true, cell[0], cell[1], null, request);
        }

        Move move = null;
        if (request.puzzle != null) {
            PuzzleSolver searchSolver = new PuzzleSolver();
            move = searchSolver.chooseReply(searchState, request.puzzle,
                    request.puzzle.movesLimit - request.puzzleMoves, request.puzzleCaptures);
        }
        if (Thread.currentThread().isInterrupted()) {
            return null;
        }
        if (move == null) {
            move = request.searchAi.chooseMove(searchState, request.depth);
        }
        if (Thread.currentThread().isInterrupted()) {
            return null;
        }
        return new ComputerTurn(false, -1, -1, move, request);
    }

    // Применяет результат поиска в Swing-потоке, только если позиция не изменилась.
    public boolean applyComputerTurn(ComputerTurn turn) {
        if (turn == null || !isComputerTurn()
                || turn.gameVersion != gameVersion
                || turn.expectedHash != state.getHash()
                || turn.expectedMoveCount != state.getMoveCount()
                || turn.expectedPlayer != getActivePlayer()
                || turn.expectedDepth != aiDepth) {
            return false;
        }

        if (turn.foxPlacement) {
            if (state.isFoxPlaced()) {
                return false;
            }
            state.placeFox(turn.foxRow, turn.foxCol);
            gameVersion++;
            updateResult();
            return true;
        }

        if (turn.move == null) {
            updateResult();
            return true;
        }

        MoveGenerator.getMoves(state, tempMoves);
        for (int i = 0; i < tempMoves.size(); i++) {
            Move legal = tempMoves.get(i);
            if (sameMove(legal, turn.move)) {
                applyMove(legal);
                return true;
            }
        }
        return false;
    }

    private boolean sameMove(Move first, Move second) {
        return first.fromRow == second.fromRow && first.fromCol == second.fromCol
                && first.toRow == second.toRow && first.toCol == second.toCol
                && first.capturedRow == second.capturedRow && first.capturedCol == second.capturedCol;
    }

    // Совместимый синхронный вызов для вспомогательных сценариев и тестов.
    // В интерфейсе игры используется SwingWorker.
    public void doComputerStep() {
        ComputerTurnRequest request = createComputerTurnRequest();
        applyComputerTurn(calculateComputerTurn(request));
    }

    // ---------- Подсказка ----------

    // Глубина поиска для подсказки: небольшая, чтобы подсказка появлялась сразу.
    private static final int HINT_DEPTH = 4;

    // Возвращает лучший ход для игрока, чей сейчас ход (или null, если подсказывать нечего).
    // Для постановки лисы лучше использовать getFoxStartHint.
    public Move getHintMove() {
        if (isGameOver() || !state.isFoxPlaced() || puzzle != null) {
            return null;     // в задачах подсказок нет: думайте сами
        }
        return ai.chooseMove(state, HINT_DEPTH);
    }

    // Возвращает лучшую стартовую клетку лисы {строка, столбец}.
    public int[] getFoxStartHint() {
        if (isGameOver() || state.isFoxPlaced()) {
            return null;
        }
        return ai.chooseFoxStart(state, 3);
    }

    // ---------- Отмена хода ----------

    // Можно ли отменить ход? Против компьютера отменяются сразу два хода (свой и компьютера).
    public boolean canUndo() {
        if (puzzle != null) {
            return false;    // в задачах ход не отменить: есть кнопка «Заново»
        }
        boolean twoHumans = isHuman[0] && isHuman[1];
        if (twoHumans) {
            return stackSize >= 1;
        }
        return stackSize >= 2;
    }

    // Отменяет ход (или два хода против компьютера), пока снова не наступит ход человека.
    public void undo() {
        if (!canUndo()) {
            return;
        }
        do {
            stackSize--;
            state.undoMove(moveStack[stackSize]);
            updateResult();
        } while (stackSize > 0 && !isHumanTurn());
        gameVersion++;
        lastMove = stackSize > 0 ? moveStack[stackSize - 1] : null;
    }

    // ---------- Служебные методы ----------

    // Выполняет ход: меняет состояние, кладёт ход в стек, запоминает позицию для компьютера.
    private void applyMove(Move move) {
        // Кто ходит: после makeMove ход перейдёт к сопернику, поэтому запоминаем до хода.
        boolean humanMoves = isHuman[state.getCurrentPlayer()];
        state.makeMove(move);
        gameVersion++;
        moveStack[stackSize] = move;
        stackSize++;
        ai.remember(state);
        lastMove = move;
        updateResult();
        if (puzzle != null && humanMoves) {
            puzzleMoves++;
            if (move.isCapture() && !puzzle.geeseHuman) {
                puzzleCaptures++;
            }
        }
        checkPuzzle();
        // Ход человека не привёл к успеху, и при лучшей защите решения уже нет: не мучаем, сразу заканчиваем.
        if (puzzle != null && humanMoves && puzzleOutcome == PUZZLE_RUNNING
                && !solver.stillSolvable(state, puzzle, puzzle.movesLimit - puzzleMoves, puzzleCaptures)) {
            puzzleOutcome = PUZZLE_FAILED;
            puzzleDeadEnd = true;
        }
    }

    // Проверяет, решена ли задача или уже ясно, что не решена.
    private void checkPuzzle() {
        if (puzzle == null || puzzleOutcome != PUZZLE_RUNNING) {
            return;
        }
        boolean outOfMoves = puzzleMoves >= puzzle.movesLimit;
        if (puzzle.geeseHuman) {
            if (result == GameRules.RESULT_GEESE_WIN) {
                puzzleOutcome = PUZZLE_SOLVED;          // лиса заперта
            } else if (result != GameRules.RESULT_NONE || outOfMoves) {
                puzzleOutcome = PUZZLE_FAILED;
            }
        } else {
            if (puzzleCaptures >= puzzle.captureGoal) {
                puzzleOutcome = PUZZLE_SOLVED;          // съели нужное число гусей
            } else if (result != GameRules.RESULT_NONE || outOfMoves) {
                puzzleOutcome = PUZZLE_FAILED;
            }
        }
    }

    // Пересчитывает результат партии.
    private void updateResult() {
        if (!state.isFoxPlaced()) {
            result = GameRules.RESULT_NONE;
            return;
        }
        MoveGenerator.getMoves(state, tempMoves);
        result = state.getResult(tempMoves);
    }

    // ---------- Данные для интерфейса ----------
    public GameState getState() { return state; }
    public int getResult() { return result; }
    public Move getLastMove() { return lastMove; }
    public int getMoveCount() { return state.getMoveCount(); }
}
