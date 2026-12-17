package backend.core;

import backend.bot.*;
import backend.modes.*;
import frontend.achievements.*;
import frontend.effects.*;
import frontend.graphics.*;
import frontend.sound.*;
import frontend.themes.*;
import frontend.ui.*;

// Сборник задач. Все позиции проверены программой перебора: у каждой задачи есть решение,
// которое работает при любой защите соперника, и оно не находится за меньшее число ходов.
// Позиции записаны строками: '.' пусто, 'G' гусь, 'F' лиса, '#' клетки нет.
public class PuzzleBook {
    private static final Puzzle[] PUZZLES = {
        // ---- Задачи, которые были с самого начала (номера не меняем, чтобы сохранилось решённое) ----
        trap("Мат в 1 ход", 1, 0, "##...##", "##...##", ".......", "GGGGGGG", "GGGGGGG", "##..G##", "##GGF##"),
        capture("Двойной удар", 2, 2, 0, "##...##", "##...##", "G.F.G.G", ".GGGGGG", "GGGG.G.", "##GG.##", "##..G##"),
        trap("Мат в 1 ход", 1, 0, "##...##", "##...##", "GG..GGG", ".GG...G", ".GG.GGF", "##GG.##", "##...##"),
        capture("Двойной удар", 2, 2, 0, "##G..##", "##...##", "GG..G.G", "GG...GF", "..GGG.G", "##GG.##", "##...##"),
        trap("Мат в 2 хода", 2, 0, "##...##", "##...##", ".......", "GGGGGGG", "GG.GGGG", "##GFG##", "##GG.##"),
        capture("Двойной удар", 2, 2, 0, "##...##", "##...##", ".F....G", "GGGGGG.", "GGG.GGG", "##GGG##", "##...##"),
        trap("Мат в 2 хода", 2, 0, "##...##", "##...##", "G..G.G.", "G.G.G.G", "GGGGGGG", "##FG.##", "##G.G##"),
        capture("Тихий ход", 3, 2, 1, "##...##", "##G..##", "GG...G.", "GG.GFGG", "G.GGG.G", "##.GG##", "##G..##"),
        trap("Мат в 3 хода", 3, 1, "##...##", "##...##", ".......", "GGGGGGG", "GGGGGGG", "##.GG##", "##GF.##"),
        capture("Тихий ход", 3, 2, 1, "##.G.##", "##...##", "..G....", "GG.GGGG", ".GGGGGG", "##F.G##", "##.G.##"),
        trap("Мат в 3 хода", 3, 1, "##...##", "##G..##", "GGGG.GG", ".G.GG.G", "..GGGGF", "##.GG##", "##...##"),
        capture("Тихий ход", 3, 2, 1, "##...##", "##...##", "GFG.GGG", "GGGG.GG", "..GG...", "##..G##", "##G..##"),
        // ---- Лёгкие ----
        trap("Мат в 1 ход", 1, 0, "##...##", "##.G.##", "G.GG...", ".GG...G", "GG..G..", "##GGG##", "##FGG##"),
        trap("Мат в 1 ход", 1, 0, "##...##", "##..G##", ".GG.GGF", "GG..GGG", ".G....G", "##G..##", "##G.G##"),
        trap("Мат в 1 ход", 1, 0, "##...##", "##..G##", "GG..GG.", "..G..G.", ".G..GG.", "##GGG##", "##GGF##"),
        capture("Двойной удар", 2, 2, 0, "##...##", "##.G.##", "GG.G...", "GGGGG..", "GGF...G", "##G.G##", "##G..##"),
        capture("Двойной удар", 2, 2, 0, "##...##", "##G..##", "..G.G.G", "..G.G..", "GG.F.G.", "##..G##", "##...##"),
        capture("Двойной удар", 2, 2, 0, "##...##", "##GGG##", "....FG.", "G..GGG.", "G....G.", "##...##", "##.G.##"),
        capture("Двойной удар", 2, 2, 0, "##...##", "##.G.##", "G......", "G.FG.G.", "..G.G..", "##G..##", "##GGG##"),
        capture("Двойной удар", 2, 2, 0, "##...##", "##G.G##", "....G..", ".GG..GG", "...FGG.", "##...##", "##.GG##"),
        capture("Двойной удар", 2, 2, 0, "##...##", "##...##", "..G..GG", ".GGG.G.", "G...GG.", "##..F##", "##GG.##"),
        trap("Мат в 2 хода", 2, 0, "##G..##", "##.G.##", "...G...", ".GGGG.G", "..GGGG.", "##GG.##", "##GFG##"),
        trap("Мат в 2 хода", 2, 0, "##...##", "##...##", ".......", "..GG.G.", "..GGG.G", "##GFG##", "##GG.##"),
        trap("Мат в 2 хода", 2, 0, "##G..##", "##..G##", ".G....G", "G.G.G.G", ".GGG.G.", "##GGG##", "##.FG##"),
        trap("Мат в 2 хода", 2, 0, "##...##", "##..G##", ".GGGGGG", "G...GGF", "...GG.G", "##GG.##", "##.G.##"),
        // ---- Средние ----
        capture("Тихий ход", 3, 2, 1, "##GG.##", "##.GG##", "GFGGG..", "..GG.G.", ".GG....", "##.G.##", "##...##"),
        capture("Тихий ход", 3, 2, 1, "##...##", "##GGG##", ".......", "...GGG.", "..GG.G.", "##GF.##", "##G..##"),
        capture("Тихий ход", 3, 2, 1, "##G..##", "##GFG##", "..G.GG.", "G.GG.G.", "..G....", "##G..##", "##...##"),
        capture("Тихий ход", 3, 2, 1, "##.G.##", "##GG.##", "G..GG.G", "GFG....", "...G...", "##...##", "##.GG##"),
        capture("Тихий ход", 3, 2, 1, "##..G##", "##GF.##", ".GGG..G", "..GG..G", ".....GG", "##...##", "##..G##"),
        capture("Тройной удар", 3, 3, 1, "##..G##", "##..G##", "G...GF.", ".GGGG.G", "..G.GG.", "##G.G##", "##...##"),
        capture("Тройной удар", 3, 3, 1, "##GG.##", "##GG.##", "...G.GG", ".GGGG..", ".G..FGG", "##.G.##", "##...##"),
        capture("Тройной удар", 3, 3, 1, "##...##", "##...##", ".G.GGG.", ".GF..G.", ".GGGGGG", "##...##", "##.GG##"),
        capture("Тройной удар", 3, 3, 1, "##G..##", "##G..##", "FG.....", "GGGGG..", "G..G.GG", "##.GG##", "##...##"),
        trap("Мат в 3 хода", 3, 1, "##...##", "##GG.##", "G.GGG..", "FGG..G.", "G.GG.G.", "##G..##", "##G.G##"),
        trap("Мат в 3 хода", 3, 1, "##G..##", "##...##", "..GG...", ".GGG..G", "...GGG.", "##GGF##", "##G.G##"),
        trap("Мат в 3 хода", 3, 1, "##...##", "##.G.##", ".......", "GG.G..G", "GGGGG.G", "##GGG##", "##F.G##"),
        trap("Мат в 3 хода", 3, 1, "##...##", "##.G.##", "...G.GF", "..GGG.G", "...GGGG", "##...##", "##...##"),
        trap("Мат в 3 хода", 3, 1, "##GG.##", "##...##", ".GGGGG.", "FGG....", "GG.GG.G", "##G..##", "##G..##"),
        trap("Мат в 3 хода", 3, 1, "##.G.##", "##G.G##", "...GGGG", "..G.GGF", "G..GGG.", "##...##", "##.GG##"),
        // ---- Сложные ----
        capture("Тройной удар", 3, 3, 2, "##..G##", "##G.F##", ".GGGGGG", "...G...", ".G.GGGG", "##.G.##", "##...##"),
        capture("Тройной удар", 3, 3, 2, "##.G.##", "##.G.##", ".G.G...", "GGG..G.", "FG....G", "##.G.##", "##...##"),
        capture("Долгая охота", 4, 2, 2, "##.G.##", "##.GF##", "G....GG", "...G...", "..GG...", "##...##", "##...##"),
        capture("Долгая охота", 4, 2, 2, "##GGG##", "##.FG##", "..G.GG.", ".G.G..G", "GG.....", "##.GG##", "##..G##"),
        capture("Долгая охота", 4, 2, 2, "##G..##", "##G..##", "..GG..G", "G....GG", "G.....F", "##G..##", "##..G##"),
        capture("Долгая охота", 4, 2, 2, "##.GF##", "##..G##", "GGG.GGG", "....G..", ".G.....", "##G.G##", "##G.G##"),
        capture("Долгая охота", 4, 2, 2, "##G..##", "##FG.##", "G...G..", "GG.GG.G", ".....G.", "##...##", "##..G##"),
        capture("Долгая охота", 4, 2, 2, "##...##", "##...##", "G......", "G.GG.G.", "...GGFG", "##.G.##", "##.G.##"),
        capture("Тройной удар", 4, 3, 2, "##...##", "##G..##", "G.G.G.G", ".GG....", ".FG.GG.", "##...##", "##...##"),
        capture("Тройной удар", 4, 3, 2, "##GG.##", "##..G##", "....G..", ".GG.G..", "...GGG.", "##.FG##", "##.GG##"),
        capture("Тройной удар", 4, 3, 2, "##.G.##", "##.G.##", "...G...", ".GGGGG.", "GG....F", "##..G##", "##.GG##"),
        capture("Тройной удар", 4, 3, 2, "##G.G##", "##G..##", "...G...", "...G.GF", "G..GGG.", "##...##", "##.GG##"),
        capture("Долгая охота", 4, 2, 2, "##.G.##", "##GG.##", "G.G....", "GFGG.G.", ".G.....", "##G.G##", "##...##"),
        trap("Мат в 4 хода", 4, 2, "##...##", "##...##", "..G....", "GGGGGG.", "G.GG.GG", "##.FG##", "##GGG##"),
        trap("Мат в 4 хода", 4, 2, "##...##", "##G..##", "GGGG...", ".GG...G", "FGG..G.", "##G..##", "##.GG##"),
        trap("Мат в 4 хода", 4, 2, "##...##", "##.G.##", ".G..GG.", "..GGGGF", "G.G.GGG", "##.GG##", "##...##"),
        trap("Мат в 4 хода", 4, 2, "##GF.##", "##GGG##", ".G.GGGG", ".G.G..G", ".G.....", "##...##", "##GGG##"),
        trap("Мат в 4 хода", 4, 2, "##G.G##", "##GFG##", ".G.GGG.", ".GGG.GG", "G......", "##...##", "##...##"),
        trap("Мат в 4 хода", 4, 2, "##G..##", "##G..##", "GGG....", "FGGG.GG", ".GGGG.G", "##G..##", "##...##"),
        trap("Мат в 4 хода", 4, 2, "##...##", "##..G##", "...G.G.", "...GGGF", "G.G.GGG", "##GGG##", "##.GG##"),
        trap("Мат в 4 хода", 4, 2, "##...##", "##.G.##", "GG.GGGG", ".G..GGG", ".G.GGF.", "##.GG##", "##...##"),
    };

    // Задача за гусей: заприте лису за moves ходов.
    private static Puzzle trap(String title, int moves, int level, String... rows) {
        String task = "Вы за гусей, ваш ход. Заприте лису за " + movesText(moves) + ". Лиса будет защищаться.";
        return new Puzzle(title, task, rows, true, moves, 0, level);
    }

    // Задача за лису: съешьте goal гусей за moves ходов.
    private static Puzzle capture(String title, int moves, int goal, int level, String... rows) {
        String task = "Вы за лису, ваш ход. Съешьте " + goal + " гусей за " + movesText(moves) + ". Гуси будут защищаться.";
        return new Puzzle(title, task, rows, false, moves, goal, level);
    }

    // "1 ход", "2 хода", "3 хода".
    public static String movesText(int moves) {
        return moves == 1 ? "1 ход" : moves + " хода";
    }

    public static final String[] LEVEL_NAMES = {"Лёгкие", "Средние", "Сложные"};

    // Номера задач уровня в порядке показа: сначала с меньшим числом ходов, при равенстве по номеру.
    public static int[] indicesOf(int level) {
        java.util.List<Integer> list = new java.util.ArrayList<>();
        for (int i = 0; i < PUZZLES.length; i++) {
            if (PUZZLES[i].level == level) {
                list.add(i);
            }
        }
        list.sort((x, y) -> PUZZLES[x].movesLimit != PUZZLES[y].movesLimit
                ? PUZZLES[x].movesLimit - PUZZLES[y].movesLimit : x - y);
        int[] result = new int[list.size()];
        for (int i = 0; i < result.length; i++) {
            result[i] = list.get(i);
        }
        return result;
    }

    // Следующая задача после index: в том же уровне, потом в следующем. -1, если дальше нет.
    public static int next(int index) {
        int level = PUZZLES[index].level;
        int[] list = indicesOf(level);
        for (int i = 0; i < list.length; i++) {
            if (list[i] == index) {
                if (i + 1 < list.length) {
                    return list[i + 1];
                }
                break;
            }
        }
        for (int l = level + 1; l < 3; l++) {
            int[] more = indicesOf(l);
            if (more.length > 0) {
                return more[0];
            }
        }
        return -1;
    }

    // Номер задачи внутри её уровня (с нуля).
    public static int positionInLevel(int index) {
        int[] list = indicesOf(PUZZLES[index].level);
        for (int i = 0; i < list.length; i++) {
            if (list[i] == index) {
                return i;
            }
        }
        return 0;
    }

    // Сколько всего задач.
    public static int count() {
        return PUZZLES.length;
    }

    // Задача по номеру (с нуля).
    public static Puzzle get(int index) {
        return PUZZLES[index];
    }
}
