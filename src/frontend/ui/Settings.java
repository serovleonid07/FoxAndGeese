package frontend.ui;

import backend.bot.*;
import backend.core.*;
import backend.modes.*;
import frontend.achievements.*;
import frontend.effects.*;
import frontend.graphics.*;
import frontend.sound.*;
import frontend.themes.*;

import java.awt.Color;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;

// Настройки и статистика, которые помнятся между запусками игры.
// Хранятся в обычном текстовом файле в домашней папке пользователя:
//   строка 1: номер темы (0 день, 1 вечер, 2 зима);
//   строка 2: девять чисел: для каждой сложности (лёгкая, средняя, сложная) побед, поражений, ничьих
//             (партии «человек против компьютера»);
//   строка 3: три числа для партий «человек против человека»: победы гусей, победы лисы, ничьи;
//   строка 4: решённые задачи (одно число, в котором каждый бит — одна задача);
//   строка 5: время на ход в партии двух игроков в секундах (0 — без ограничения);
//   строка 6: эффекты тем включены (1) или выключены (0);
//   строка 7: звук включён (1) или выключен (0).
// Все поля и методы статические, поэтому класс можно вызывать из любого места программы.
public class Settings {
    public static final int THEME_DAY = 0;
    public static final int THEME_EVENING = 1;
    public static final int THEME_WINTER = 2;
    public static final int THEME_CYCLE = 3;
    public static final int THEME_RAIN = 4;
    public static final String[] THEME_NAMES = {"День", "Вечер", "Зима", "Смена суток", "Дождь"};

    public static final int LEVELS = 3;     // число уровней сложности
    public static final int WIN = 0;        // номера в массиве статистики
    public static final int LOSS = 1;
    public static final int DRAW = 2;

    // Для партий двух людей: кто выиграл.
    public static final int HH_GEESE = 0;
    public static final int HH_FOX = 1;
    public static final int HH_DRAW = 2;

    // Файл с настройками.
    private static final File FILE = new File(System.getProperty("user.home"), ".fox_and_geese.txt");

    private static int theme = THEME_DAY;
    private static final int[][] stats = new int[LEVELS][3];   // stats[сложность][победа/поражение/ничья]
    private static final int[] humanStats = new int[3];   // партии двух людей: гуси, лиса, ничьи
    private static long solvedMask = 0;      // решённые задачи: бит номер i равен 1, если задача i решена
    private static int turnSeconds = 0;      // время на ход для двух игроков (0 = без таймера)
    private static boolean effects = true;     // живые эффекты тем (яблоки, снег, фонарик...)
    private static boolean sound = true;       // звуки
    private static boolean fullscreen = true;  // полноэкранный режим (по умолчанию включён)
    private static String foxSkin = "fox_classic";       // надетые наряды (см. Skins)
    private static String gooseSkin = "goose_classic";
    private static boolean skinAuto = false;   // подбирать наряд по теме
    private static int masterVolume = 80;      // громкость 0..100: общая, звуки действий, фоновые звуки
    private static int sfxVolume = 100;
    private static int ambientVolume = 70;
    private static boolean loaded = false;

    // ---------- Тема ----------

    public static int getTheme() {
        load();
        return theme;
    }

    public static void setTheme(int value) {
        load();
        if (value == THEME_EVENING && theme != THEME_EVENING) {
            eveningPhase = new java.util.Random().nextInt(8);     // каждый раз при выборе «Вечера» луна в случайной фазе
        }
        theme = value;
        Color[] old = MenuStyle.applyTheme(value);
        save();
        for (java.util.function.Consumer<Color[]> l : themeListeners) {
            l.accept(old);
        }
    }

    private static final java.util.List<java.util.function.Consumer<Color[]>> themeListeners = new java.util.ArrayList<>();

    // Кто-то хочет знать о смене темы (получает прежнюю палитру меню, чтобы перекрасить надписи).
    public static void addThemeListener(java.util.function.Consumer<Color[]> listener) {
        themeListeners.add(listener);
    }

    // Фаза луны на теме «Вечер»: 0 новолуние, 1-3 растущая, 4 полнолуние, 5-7 старая (убывающая).
    private static int eveningPhase = new java.util.Random().nextInt(8);

    public static int getEveningPhase() {
        return eveningPhase;
    }

    private static int parseVolume(String line, int fallback) {
        try {
            return Math.max(0, Math.min(100, Integer.parseInt(line.trim())));
        } catch (Exception e) {
            return fallback;
        }
    }

    // ---------- Громкость ----------

    public static int getMasterVolume() {
        load();
        return masterVolume;
    }

    public static void setMasterVolume(int v) {
        load();
        masterVolume = Math.max(0, Math.min(100, v));
        save();
    }

    public static int getSfxVolume() {
        load();
        return sfxVolume;
    }

    public static void setSfxVolume(int v) {
        load();
        sfxVolume = Math.max(0, Math.min(100, v));
        save();
    }

    public static int getAmbientVolume() {
        load();
        return ambientVolume;
    }

    public static void setAmbientVolume(int v) {
        load();
        ambientVolume = Math.max(0, Math.min(100, v));
        save();
    }

    // ---------- Наряды ----------

    public static String getFoxSkin() {
        load();
        return foxSkin;
    }

    public static void setFoxSkin(String id) {
        load();
        foxSkin = id;
        save();
    }

    public static String getGooseSkin() {
        load();
        return gooseSkin;
    }

    public static void setGooseSkin(String id) {
        load();
        gooseSkin = id;
        save();
    }

    private static boolean hintsUnlimited = false;   // снять ограничение на число подсказок за партию

    public static boolean isHintsUnlimited() {
        load();
        return hintsUnlimited;
    }

    public static void setHintsUnlimited(boolean value) {
        load();
        hintsUnlimited = value;
        save();
    }

    public static boolean isSkinAuto() {
        load();
        return skinAuto;
    }

    public static void setSkinAuto(boolean value) {
        load();
        skinAuto = value;
        save();
    }

    // ---------- Полноэкранный режим ----------

    public static boolean isFullscreen() {
        load();
        return fullscreen;
    }

    public static void setFullscreen(boolean value) {
        load();
        fullscreen = value;
        save();
    }

    // ---------- Эффекты и звук ----------

    public static boolean isEffects() {
        load();
        return effects;
    }

    public static void setEffects(boolean value) {
        load();
        effects = value;
        save();
    }

    public static boolean isSound() {
        load();
        return sound;
    }

    public static void setSound(boolean value) {
        load();
        sound = value;
        save();
    }

    // ---------- Статистика ----------

    // Записывает итог партии против компьютера. level: 0, 1 или 2; kind: WIN, LOSS или DRAW.
    public static void addResult(int level, int kind) {
        load();
        stats[level][kind]++;
        save();
    }

    public static int getCount(int level, int kind) {
        load();
        return stats[level][kind];
    }

    // Записывает итог партии двух людей. kind: HH_GEESE, HH_FOX или HH_DRAW.
    public static void addHumanResult(int kind) {
        load();
        humanStats[kind]++;
        save();
    }

    public static int getHumanCount(int kind) {
        load();
        return humanStats[kind];
    }

    // ---------- Задачи ----------

    public static boolean isPuzzleSolved(int index) {
        load();
        return (solvedMask & (1L << index)) != 0;
    }

    public static void setPuzzleSolved(int index) {
        load();
        solvedMask |= 1L << index;
        save();
    }

    // ---------- Таймер хода ----------

    public static int getTurnSeconds() {
        load();
        return turnSeconds;
    }

    public static void setTurnSeconds(int seconds) {
        load();
        turnSeconds = seconds;
        save();
    }

    // Обнуляет статистику.
    public static void resetStats() {
        load();
        for (int level = 0; level < LEVELS; level++) {
            for (int kind = 0; kind < 3; kind++) {
                stats[level][kind] = 0;
            }
        }
        for (int kind = 0; kind < 3; kind++) {
            humanStats[kind] = 0;
        }
        save();
    }

    // ---------- Файл ----------

    // Читает файл один раз. Если файла нет или он испорчен, остаются значения по умолчанию.
    private static void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        if (!FILE.exists()) {
            return;
        }
        try (BufferedReader reader = new BufferedReader(new FileReader(FILE))) {
            String line1 = reader.readLine();
            String line2 = reader.readLine();
            String line3 = reader.readLine();   // строки 3-5 могут отсутствовать в старом файле
            String line4 = reader.readLine();
            String line5 = reader.readLine();
            String line6 = reader.readLine();   // строки 6-7 тоже могут отсутствовать в старом файле
            String line7 = reader.readLine();
            String line8 = reader.readLine();   // строка 8: полный экран (в старых файлах нет)
            String line9 = reader.readLine();   // строки 9-11: наряды
            String line10 = reader.readLine();
            String line11 = reader.readLine();
            String line12 = reader.readLine();   // строки 12-14: громкость
            String line13 = reader.readLine();
            String line14 = reader.readLine();
            String line15 = reader.readLine();   // строка 15: подсказки без ограничений
            int newTheme = Integer.parseInt(line1.trim());
            String[] parts = line2.trim().split(" ");
            int[][] newStats = new int[LEVELS][3];
            for (int i = 0; i < LEVELS * 3; i++) {
                newStats[i / 3][i % 3] = Integer.parseInt(parts[i]);
            }
            int[] newHuman = new int[3];
            if (line3 != null) {
                String[] humanParts = line3.trim().split(" ");
                for (int i = 0; i < 3; i++) {
                    newHuman[i] = Integer.parseInt(humanParts[i]);
                }
            }
            long newMask = line4 == null ? 0 : Long.parseLong(line4.trim());
            int newSeconds = line5 == null ? 0 : Integer.parseInt(line5.trim());
            boolean newEffects = line6 == null || !line6.trim().equals("0");
            boolean newSound = line7 == null || !line7.trim().equals("0");
            boolean newFullscreen = line8 == null || !line8.trim().equals("0");
            // Всё прочиталось: применяем.
            solvedMask = newMask;
            turnSeconds = newSeconds;
            effects = newEffects;
            sound = newSound;
            fullscreen = newFullscreen;
            if (line9 != null && !line9.trim().isEmpty()) {
                foxSkin = line9.trim();
            }
            if (line10 != null && !line10.trim().isEmpty()) {
                gooseSkin = line10.trim();
            }
            skinAuto = line11 != null && line11.trim().equals("1");
            masterVolume = parseVolume(line12, 80);
            sfxVolume = parseVolume(line13, 100);
            ambientVolume = parseVolume(line14, 70);
            hintsUnlimited = line15 != null && line15.trim().equals("1");
            humanStats[0] = newHuman[0];
            humanStats[1] = newHuman[1];
            humanStats[2] = newHuman[2];
            if (newTheme >= 0 && newTheme < THEME_NAMES.length) {
                theme = newTheme;
                MenuStyle.applyTheme(theme);
            }
            for (int level = 0; level < LEVELS; level++) {
                stats[level] = newStats[level];
            }
        } catch (IOException | RuntimeException e) {
            // Файл испорчен: просто игнорируем его.
        }
    }

    // Записывает файл. Если не получилось (нет прав), молча пропускаем: игре это не мешает.
    private static void save() {
        try (FileWriter writer = new FileWriter(FILE)) {
            StringBuilder text = new StringBuilder();
            text.append(theme).append("\n");
            for (int level = 0; level < LEVELS; level++) {
                for (int kind = 0; kind < 3; kind++) {
                    text.append(stats[level][kind]).append(" ");
                }
            }
            text.append("\n");
            text.append(humanStats[0]).append(" ").append(humanStats[1]).append(" ").append(humanStats[2]).append("\n");
            text.append(solvedMask).append("\n");
            text.append(turnSeconds).append("\n");
            text.append(effects ? 1 : 0).append("\n");
            text.append(sound ? 1 : 0).append("\n");
            text.append(fullscreen ? 1 : 0).append("\n");
            text.append(foxSkin).append("\n");
            text.append(gooseSkin).append("\n");
            text.append(skinAuto ? 1 : 0).append("\n");
            text.append(masterVolume).append("\n");
            text.append(sfxVolume).append("\n");
            text.append(ambientVolume).append("\n");
            text.append(hintsUnlimited ? 1 : 0).append("\n");
            writer.write(text.toString());
        } catch (IOException e) {
            // не страшно
        }
    }
}
