package backend.services;

import backend.core.Board;
import backend.core.GameRules;
import backend.core.GameState;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Properties;

// Сервис отдельного сохранения партии. Настройки и статистика хранятся отдельно.
public class GameSaveService {
    private static final String SAVE_VERSION = "1";
    private final Path savePath;

    public GameSaveService() {
        this(Path.of(System.getProperty("user.home"), ".foxandgeese", "save.properties"));
    }

    // Отдельный путь нужен в том числе для автоматических тестов.
    public GameSaveService(Path savePath) {
        if (savePath == null) {
            throw new IllegalArgumentException("Путь сохранения не задан");
        }
        this.savePath = savePath.toAbsolutePath();
    }

    public boolean hasSave() {
        return Files.isRegularFile(savePath);
    }

    public Path getSavePath() {
        return savePath;
    }

    public void save(GameState state, boolean geeseHuman, boolean foxHuman, int depth) throws IOException {
        if (state == null || !state.isFoxPlaced()) {
            throw new IllegalArgumentException("Нельзя сохранить партию до постановки лисы");
        }
        if (depth < 1 || depth > 10) {
            throw new IllegalArgumentException("Некорректная сложность компьютера");
        }

        Properties data = new Properties();
        data.setProperty("version", SAVE_VERSION);
        data.setProperty("rows", String.join("/", state.toRows()));
        data.setProperty("currentPlayer", Integer.toString(state.getCurrentPlayer()));
        data.setProperty("moveCount", Integer.toString(state.getMoveCount()));
        data.setProperty("geeseHuman", Boolean.toString(geeseHuman));
        data.setProperty("foxHuman", Boolean.toString(foxHuman));
        data.setProperty("depth", Integer.toString(depth));

        Path parent = savePath.getParent();
        Files.createDirectories(parent);
        Path temp = Files.createTempFile(parent, "foxandgeese-", ".tmp");
        try {
            try (OutputStream output = Files.newOutputStream(temp)) {
                data.store(output, "Fox and Geese saved game");
            }
            try {
                Files.move(temp, savePath, StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(temp, savePath, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    public SaveData load() throws IOException {
        if (!Files.isRegularFile(savePath)) {
            throw new NoSuchFileException(savePath.toString());
        }

        Properties data = new Properties();
        try (InputStream input = Files.newInputStream(savePath)) {
            data.load(input);
        }

        if (!SAVE_VERSION.equals(data.getProperty("version"))) {
            throw new IOException("Версия файла сохранения не поддерживается");
        }

        String[] rows = data.getProperty("rows", "").split("/", -1);
        validateRows(rows);

        int player = parseInt(data, "currentPlayer");
        int moveCount = parseInt(data, "moveCount");
        int depth = parseInt(data, "depth");
        if (player != GameRules.PLAYER_GEESE && player != GameRules.PLAYER_FOX) {
            throw new IOException("В сохранении указан неизвестный игрок");
        }
        if (moveCount < 0 || moveCount > GameRules.MAX_MOVES) {
            throw new IOException("В сохранении указано некорректное количество ходов");
        }
        if (depth < 1 || depth > 10) {
            throw new IOException("В сохранении указана некорректная сложность");
        }

        boolean geeseHuman = parseBoolean(data, "geeseHuman");
        boolean foxHuman = parseBoolean(data, "foxHuman");
        return new SaveData(rows, player, moveCount, geeseHuman, foxHuman, depth);
    }

    private static int parseInt(Properties data, String key) throws IOException {
        try {
            return Integer.parseInt(data.getProperty(key, ""));
        } catch (NumberFormatException ex) {
            throw new IOException("Некорректное поле сохранения: " + key, ex);
        }
    }

    private static boolean parseBoolean(Properties data, String key) throws IOException {
        String value = data.getProperty(key);
        if ("true".equals(value)) {
            return true;
        }
        if ("false".equals(value)) {
            return false;
        }
        throw new IOException("Некорректное поле сохранения: " + key);
    }

    private static void validateRows(String[] rows) throws IOException {
        if (rows.length != GameRules.BOARD_SIZE) {
            throw new IOException("В сохранении должно быть ровно 7 строк поля");
        }
        Board shape = new Board();
        int foxes = 0;
        int geese = 0;
        for (int row = 0; row < GameRules.BOARD_SIZE; row++) {
            if (rows[row].length() != GameRules.BOARD_SIZE) {
                throw new IOException("Строка поля должна содержать 7 символов");
            }
            for (int col = 0; col < GameRules.BOARD_SIZE; col++) {
                char cell = rows[row].charAt(col);
                boolean inside = shape.isInside(row, col);
                if (!inside) {
                    if (cell != '#') {
                        throw new IOException("В сохранении нарушена форма игрового поля");
                    }
                } else if (cell == 'F') {
                    foxes++;
                } else if (cell == 'G') {
                    geese++;
                } else if (cell != '.') {
                    throw new IOException("В сохранении обнаружен неизвестный символ");
                }
            }
        }
        if (foxes != 1 || geese > GameRules.GEESE_AT_START) {
            throw new IOException("В сохранении некорректное количество фигур");
        }
    }

    public static final class SaveData {
        private final String[] rows;
        private final int currentPlayer;
        private final int moveCount;
        private final boolean geeseHuman;
        private final boolean foxHuman;
        private final int depth;

        private SaveData(String[] rows, int currentPlayer, int moveCount,
                         boolean geeseHuman, boolean foxHuman, int depth) {
            this.rows = rows.clone();
            this.currentPlayer = currentPlayer;
            this.moveCount = moveCount;
            this.geeseHuman = geeseHuman;
            this.foxHuman = foxHuman;
            this.depth = depth;
        }

        public String[] getRows() { return rows.clone(); }
        public int getCurrentPlayer() { return currentPlayer; }
        public int getMoveCount() { return moveCount; }
        public boolean isGeeseHuman() { return geeseHuman; }
        public boolean isFoxHuman() { return foxHuman; }
        public int getDepth() { return depth; }
    }
}
