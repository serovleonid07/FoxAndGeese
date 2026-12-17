package backend.core;

import backend.bot.*;
import backend.modes.*;
import frontend.achievements.*;
import frontend.effects.*;
import frontend.graphics.*;
import frontend.sound.*;
import frontend.themes.*;
import frontend.ui.*;

// Одна задача: готовая позиция и цель.
//   Задача за гусей: заприте лису за несколько ходов (лиса защищается как может).
//   Задача за лису: съешьте нужное число гусей за несколько ходов (гуси защищаются как могут).
// Человек всегда играет за ту сторону, которой даётся задача, а за другую ходит компьютер.
public class Puzzle {
    public final String title;        // короткое название, например "Мат в 2 хода"
    public final String task;         // условие для игрока
    public final String[] rows;       // позиция: 7 строк по 7 символов (см. GameState.fromRows)
    public final boolean geeseHuman;  // true: человек за гусей, false: человек за лису
    public final int movesLimit;      // сколько ходов даётся человеку
    public final int captureGoal;     // сколько гусей надо съесть (только для задач за лису)
    public final int level;           // уровень сложности: 0 лёгкий, 1 средний, 2 сложный

    public Puzzle(String title, String task, String[] rows, boolean geeseHuman, int movesLimit, int captureGoal, int level) {
        this.title = title;
        this.task = task;
        this.rows = rows;
        this.geeseHuman = geeseHuman;
        this.movesLimit = movesLimit;
        this.captureGoal = captureGoal;
        this.level = level;
    }

    // Цель задачи одной фразой, например "заприте лису за 2 хода".
    public String goalText() {
        String moves = PuzzleBook.movesText(movesLimit);
        if (geeseHuman) {
            return "заприте лису за " + moves;
        }
        return "съешьте " + captureGoal + " гусей за " + moves;
    }

    // Создаёт начальное состояние задачи: за человека ходит та сторона, которой даётся задача.
    public GameState createState() {
        return GameState.fromRows(rows, geeseHuman ? GameRules.PLAYER_GEESE : GameRules.PLAYER_FOX);
    }
}
