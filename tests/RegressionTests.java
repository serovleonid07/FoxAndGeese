import backend.bot.AiPlayer;
import backend.services.GameSaveService;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import backend.core.Board;
import backend.core.GameRules;
import backend.core.GameState;
import backend.core.Move;
import backend.core.MoveGenerator;
import backend.core.MoveList;
import backend.core.Puzzle;
import backend.core.PuzzleBook;
import backend.modes.GameController;

/**
 * Small dependency-free regression tests.
 * Run with: bash test.sh
 */
public final class RegressionTests {
    private static int passed;

    public static void main(String[] args) throws Exception {
        testBoardShape();
        testInitialPosition();
        testMakeAndUndoRestorePosition();
        testCopyIsIndependent();
        testFoxCapture();
        testControllerRejectsAndAcceptsMoves();
        testComputerSearchUsesSnapshot();
        testStaleComputerResultIsRejected();
        testAiReturnsLegalMoveWithoutChangingState();
        testAiChoosesWinningCapture();
        testAlphaBetaMatchesPlainMinimax();
        testAiSearchStopsWhenInterrupted();
        testPuzzleBookPositionsAreValid();
        testSaveRoundTripAndRestore();
        testSaveRejectsUnsupportedVersion();
        System.out.println("Passed " + passed + " regression tests.");
    }

    private static void testBoardShape() {
        Board board = new Board();
        int cells = 0;
        for (int row = 0; row < GameRules.BOARD_SIZE; row++) {
            for (int col = 0; col < GameRules.BOARD_SIZE; col++) {
                if (board.isInside(row, col)) {
                    cells++;
                }
            }
        }
        check(cells == 33, "The board must contain 33 playable cells.");
    }

    private static void testInitialPosition() {
        GameState state = new GameState();
        check(state.getGeeseCount() == GameRules.GEESE_AT_START,
                "The initial position must contain 17 geese.");
        check(!state.isFoxPlaced(), "The fox must not be placed before the game starts.");
        check(state.getMoveCount() == 0, "The initial move count must be zero.");
    }

    private static void testMakeAndUndoRestorePosition() {
        GameState state = new GameState();
        state.placeFox(2, 2);
        MoveList moves = new MoveList();
        MoveGenerator.getMoves(state, moves);
        check(moves.size() > 0, "Geese must have a legal move after fox placement.");

        long beforeHash = state.getHash();
        int beforeGeese = state.getGeeseCount();
        int beforePlayer = state.getCurrentPlayer();
        Move move = moves.get(0);

        state.makeMove(move);
        check(state.getMoveCount() == 1, "Making a move must increase the move count.");
        check(state.getCurrentPlayer() != beforePlayer, "A move must switch the active player.");

        state.undoMove(move);
        check(state.getMoveCount() == 0, "Undo must restore the move count.");
        check(state.getHash() == beforeHash, "Undo must restore the position hash.");
        check(state.getGeeseCount() == beforeGeese, "Undo must restore the goose count.");
        check(state.getCurrentPlayer() == beforePlayer, "Undo must restore the active player.");
    }

    private static void testCopyIsIndependent() {
        GameState original = new GameState();
        original.placeFox(2, 2);
        GameState copy = original.copy();
        long originalHash = original.getHash();

        MoveList moves = new MoveList();
        MoveGenerator.getMoves(copy, moves);
        copy.makeMove(moves.get(0));

        check(original.getHash() == originalHash, "Changing a copy must not change the original state.");
        check(original.getMoveCount() == 0, "The original move count must remain unchanged.");
        check(copy.getMoveCount() == 1, "The copied state must accept moves independently.");
    }

    private static void testFoxCapture() {
        String[] rows = {
                ".......",
                ".......",
                ".......",
                "...FG..",
                ".......",
                ".......",
                "......."
        };
        GameState state = GameState.fromRows(rows, GameRules.PLAYER_FOX);
        long beforeHash = state.getHash();
        MoveList moves = new MoveList();
        MoveGenerator.getMoves(state, moves);

        Move capture = null;
        for (int i = 0; i < moves.size(); i++) {
            if (moves.get(i).isCapture()) {
                capture = moves.get(i);
                break;
            }
        }
        check(capture != null, "The fox must be able to capture an adjacent goose.");
        state.makeMove(capture);
        check(state.getGeeseCount() == 0, "A capture must remove exactly one goose.");
        check(state.getResult(new MoveList()) == GameRules.RESULT_FOX_WINS,
                "The fox must win after the goose count reaches the winning threshold.");

        state.undoMove(capture);
        check(state.getGeeseCount() == 1, "Undo must restore the captured goose.");
        check(state.getHash() == beforeHash, "Undo after a capture must restore the hash.");
    }

    private static void testControllerRejectsAndAcceptsMoves() {
        GameController controller = new GameController();
        controller.newGame(true, true, 3);

        check(!controller.tryPlaceFox(3, 0), "The fox cannot be placed on an occupied goose cell.");
        check(controller.tryPlaceFox(2, 2), "The fox can be placed on a free cell.");
        check(!controller.tryMove(5, 2, 5, 3), "The controller must reject an illegal move.");
        check(controller.tryMove(5, 2, 6, 2), "The controller must accept a legal goose move.");
        check(controller.getMoveCount() == 1, "The controller must record an accepted move.");

        controller.undo();
        check(controller.getMoveCount() == 0, "Undo must restore the controller move count.");
    }

    private static void testComputerSearchUsesSnapshot() {
        GameController controller = new GameController();
        controller.newGame(true, false, 2);

        GameController.ComputerTurnRequest startRequest = controller.createComputerTurnRequest();
        GameController.ComputerTurn foxPlacement = GameController.calculateComputerTurn(startRequest);
        check(!controller.getState().isFoxPlaced(),
                "Calculating a computer turn must not mutate the live game state.");
        check(controller.applyComputerTurn(foxPlacement),
                "The controller must apply a valid computer fox placement.");
        check(controller.getState().isFoxPlaced(), "The fox must be placed after applying the result.");

        MoveList moves = new MoveList();
        MoveGenerator.getMoves(controller.getState(), moves);
        Move gooseMove = moves.get(0);
        check(controller.tryMove(gooseMove.fromRow, gooseMove.fromCol, gooseMove.toRow, gooseMove.toCol),
                "A human goose move must be accepted.");

        long beforeHash = controller.getState().getHash();
        int beforeMoves = controller.getMoveCount();
        GameController.ComputerTurnRequest request = controller.createComputerTurnRequest();
        GameController.ComputerTurn reply = GameController.calculateComputerTurn(request);
        check(controller.getState().getHash() == beforeHash && controller.getMoveCount() == beforeMoves,
                "The background search must leave the live position unchanged.");
        check(controller.applyComputerTurn(reply), "The controller must apply the computed legal reply.");
        check(controller.getMoveCount() == beforeMoves + 1,
                "Applying a computer move must increase the move count.");
    }

    private static void testStaleComputerResultIsRejected() {
        GameController controller = new GameController();
        controller.newGame(true, false, 2);
        GameController.ComputerTurnRequest request = controller.createComputerTurnRequest();
        GameController.ComputerTurn result = GameController.calculateComputerTurn(request);

        controller.newGame(true, false, 2);
        check(!controller.applyComputerTurn(result),
                "A result from an earlier game must not be applied to a new game.");
        check(!controller.getState().isFoxPlaced(),
                "Rejecting a stale result must leave the new game untouched.");
    }

    private static void testAiReturnsLegalMoveWithoutChangingState() {
        GameState state = new GameState();
        state.placeFox(2, 2);
        long beforeHash = state.getHash();
        int beforeMoves = state.getMoveCount();
        int beforeGeese = state.getGeeseCount();

        MoveList legalMoves = new MoveList();
        MoveGenerator.getMoves(state, legalMoves);
        Move chosen = new AiPlayer().chooseMove(state, 2);

        check(chosen != null, "The AI must return a move when legal moves exist.");
        boolean legal = false;
        for (int i = 0; i < legalMoves.size(); i++) {
            if (sameMove(chosen, legalMoves.get(i))) {
                legal = true;
                break;
            }
        }
        check(legal, "The AI must return one of the legal moves.");
        check(state.getHash() == beforeHash && state.getMoveCount() == beforeMoves
                        && state.getGeeseCount() == beforeGeese,
                "The AI search must restore the original position after searching.");
    }

    private static void testAiChoosesWinningCapture() {
        String[] rows = {
                "##...##",
                "##...##",
                ".......",
                "...FG..",
                "GG.....",
                "##GG.##",
                "##GG.##"
        };
        GameState state = GameState.fromRows(rows, GameRules.PLAYER_FOX);
        Move chosen = new AiPlayer().chooseMove(state, 2);
        check(chosen != null && chosen.isCapture(),
                "The AI must choose an immediate capture that wins the game.");
        state.makeMove(chosen);
        check(state.getGeeseCount() == 6,
                "The winning capture must leave six geese.");
        MoveList replies = new MoveList();
        MoveGenerator.getMoves(state, replies);
        check(state.getResult(replies) == GameRules.RESULT_FOX_WINS,
                "The chosen capture must produce a fox victory.");
    }

    private static void testAlphaBetaMatchesPlainMinimax() {
        GameState state = new GameState();
        state.placeFox(2, 2);

        AiPlayer plain = new AiPlayer();
        plain.setUseAlphaBeta(false);
        plain.setUseTable(false);
        Move plainMove = plain.chooseMove(state.copy(), 2);

        AiPlayer optimized = new AiPlayer();
        optimized.setUseAlphaBeta(true);
        optimized.setUseTable(true);
        Move optimizedMove = optimized.chooseMove(state.copy(), 2);

        check(plainMove != null && optimizedMove != null && sameMove(plainMove, optimizedMove),
                "Alpha-beta and the transposition table must preserve the shallow minimax choice.");
    }

    private static void testPuzzleBookPositionsAreValid() {
        check(PuzzleBook.count() > 0, "The puzzle book must not be empty.");
        Board board = new Board();

        for (int index = 0; index < PuzzleBook.count(); index++) {
            Puzzle puzzle = PuzzleBook.get(index);
            check(puzzle.rows != null && puzzle.rows.length == GameRules.BOARD_SIZE,
                    "Every puzzle must contain seven board rows.");

            int foxes = 0;
            int geese = 0;
            for (int row = 0; row < GameRules.BOARD_SIZE; row++) {
                check(puzzle.rows[row] != null && puzzle.rows[row].length() == GameRules.BOARD_SIZE,
                        "Every puzzle row must contain seven cells.");
                for (int col = 0; col < GameRules.BOARD_SIZE; col++) {
                    char cell = puzzle.rows[row].charAt(col);
                    boolean inside = board.isInside(row, col);
                    check((cell == '#') == !inside,
                            "Puzzle cells must match the cross-shaped board.");
                    if (cell == 'F') {
                        foxes++;
                    } else if (cell == 'G') {
                        geese++;
                    } else {
                        check(cell == '.' || cell == '#',
                                "Puzzle cells may contain only '.', 'G', 'F', or '#'.");
                    }
                }
            }

            check(foxes == 1, "Every puzzle must contain exactly one fox.");
            check(geese > 0, "Every puzzle must contain at least one goose.");
            check(puzzle.movesLimit > 0, "Every puzzle must have a positive move limit.");
            check(puzzle.level >= 0 && puzzle.level < PuzzleBook.LEVEL_NAMES.length,
                    "Every puzzle must belong to a known difficulty level.");
            check(puzzle.geeseHuman || puzzle.captureGoal > 0,
                    "A fox puzzle must require at least one capture.");

            GameState state = puzzle.createState();
            check(state.isFoxPlaced(), "Every puzzle must create a position with a placed fox.");
            check(state.getGeeseCount() == geese,
                    "The puzzle's goose count must match its board layout.");
            check(state.getCurrentPlayer() == (puzzle.geeseHuman
                            ? GameRules.PLAYER_GEESE : GameRules.PLAYER_FOX),
                    "The player assigned by the puzzle must move first.");

            GameController controller = new GameController();
            controller.newPuzzle(puzzle, 2);
            check(controller.isPuzzle() && controller.isHumanTurn(),
                    "Every puzzle must start with the human player's turn.");
        }

        for (int level = 0; level < PuzzleBook.LEVEL_NAMES.length; level++) {
            int[] indices = PuzzleBook.indicesOf(level);
            int previousMoves = 0;
            for (int index : indices) {
                Puzzle puzzle = PuzzleBook.get(index);
                check(puzzle.level == level, "Puzzle lists must contain only their selected level.");
                check(puzzle.movesLimit >= previousMoves,
                        "Puzzles in each level must be sorted by their move limit.");
                previousMoves = puzzle.movesLimit;
            }
        }
    }

    private static void testAiSearchStopsWhenInterrupted() {
        GameState state = new GameState();
        state.placeFox(2, 2);
        long beforeHash = state.getHash();

        Thread searchThread = new Thread(() -> new AiPlayer().chooseMove(state, 12));
        searchThread.start();
        try {
            Thread.sleep(25);
            searchThread.interrupt();
            searchThread.join(3000);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new AssertionError("The test thread was interrupted unexpectedly.", ex);
        }

        check(!searchThread.isAlive(),
                "The AI search must stop promptly after its worker is interrupted.");
        check(state.getHash() == beforeHash && state.getMoveCount() == 0,
                "An interrupted AI search must restore the original game position.");
    }

    private static void testSaveRoundTripAndRestore() throws Exception {
        Path directory = Files.createTempDirectory("fox-save-test");
        Path savePath = directory.resolve("save.properties");
        try {
            GameState state = new GameState();
            state.placeFox(2, 2);
            MoveList moves = new MoveList();
            MoveGenerator.getMoves(state, moves);
            state.makeMove(moves.get(0));

            GameSaveService service = new GameSaveService(savePath);
            service.save(state, true, false, 5);
            check(service.hasSave(), "Saving a game must create a save file.");

            GameSaveService.SaveData saved = service.load();
            check(Arrays.equals(state.toRows(), saved.getRows()),
                    "Loading must restore the exact board layout.");
            check(saved.getCurrentPlayer() == state.getCurrentPlayer(),
                    "Loading must restore the active player.");
            check(saved.getMoveCount() == state.getMoveCount(),
                    "Loading must restore the total move count.");
            check(saved.isGeeseHuman() && !saved.isFoxHuman() && saved.getDepth() == 5,
                    "Loading must restore the players and AI difficulty.");

            String[] changedRows = saved.getRows();
            changedRows[0] = ".......";
            check(!Arrays.equals(changedRows, saved.getRows()),
                    "Save data must return a defensive copy of the board rows.");

            GameController controller = new GameController();
            controller.restoreSavedGame(saved.getRows(), saved.getCurrentPlayer(), saved.getMoveCount(),
                    saved.isGeeseHuman(), saved.isFoxHuman(), saved.getDepth());
            check(controller.getState().getHash() == state.getHash(),
                    "The controller must restore the saved position hash.");
            check(controller.getMoveCount() == state.getMoveCount(),
                    "The controller must restore the total move count.");
            check(!controller.canUndo(),
                    "Undo history must start empty after loading a saved position.");
        } finally {
            Files.deleteIfExists(savePath);
            Files.deleteIfExists(directory);
        }
    }

    private static void testSaveRejectsUnsupportedVersion() throws Exception {
        Path directory = Files.createTempDirectory("fox-save-bad-test");
        Path savePath = directory.resolve("save.properties");
        try {
            Files.writeString(savePath, "version=999\\n");
            GameSaveService service = new GameSaveService(savePath);
            boolean rejected = false;
            try {
                service.load();
            } catch (IOException ex) {
                rejected = true;
            }
            check(rejected, "The save service must reject unsupported save versions.");
        } finally {
            Files.deleteIfExists(savePath);
            Files.deleteIfExists(directory);
        }
    }

    private static boolean sameMove(Move first, Move second) {
        return first.fromRow == second.fromRow && first.fromCol == second.fromCol
                && first.toRow == second.toRow && first.toCol == second.toCol
                && first.capturedRow == second.capturedRow && first.capturedCol == second.capturedCol;
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
        passed++;
    }
}
