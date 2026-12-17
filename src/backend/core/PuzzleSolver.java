package backend.core;

import java.util.HashMap;

// Точный решатель задач: перебирает все ответы соперника и знает, можно ли ещё решить задачу.
// Нужен, чтобы соперник в задаче защищался как можно лучше (иначе задачу можно решить быстрее заявленного)
// и чтобы сразу понять, что решения уже нет.
public class PuzzleSolver {
    private final MoveList[] lists = new MoveList[64];
    private final HashMap<Long, Boolean> memo = new HashMap<>();
    private long nodes = 0;
    private static final long LIMIT = 4_000_000L;

    public PuzzleSolver() {
        for (int i = 0; i < lists.length; i++) {
            lists[i] = new MoveList();
        }
    }

    public void reset() {
        memo.clear();
    }

    // Поиск прервался из-за лимита: ответы ненадёжны.
    private boolean over() {
        return nodes > LIMIT;
    }

    private static Move[] copy(MoveList ml) {
        Move[] a = new Move[ml.size()];
        for (int i = 0; i < a.length; i++) {
            a[i] = ml.get(i);
        }
        return a;
    }

    // Гуси ходят, у них осталось n ходов, чтобы запереть лису.
    private boolean trap(GameState s, int n, int depth) {
        nodes++;
        if (Thread.currentThread().isInterrupted() || over() || depth > 58) {
            return false;
        }
        long key = s.getHash() * 31 + n * 2 + 1;
        Boolean got = memo.get(key);
        if (got != null) {
            return got;
        }
        MoveGenerator.getMoves(s, lists[depth]);
        boolean win = false;
        for (Move m : copy(lists[depth])) {
            s.makeMove(m);
            MoveList fl = lists[depth + 1];
            MoveGenerator.getMoves(s, fl);
            int r = s.getResult(fl);
            if (r == GameRules.RESULT_GEESE_WIN) {
                win = true;
            } else if (r == GameRules.RESULT_NONE && n > 1) {
                boolean all = true;
                for (Move f : copy(fl)) {
                    s.makeMove(f);
                    MoveList gl = lists[depth + 2];
                    MoveGenerator.getMoves(s, gl);
                    boolean ok = s.getResult(gl) == GameRules.RESULT_NONE && trap(s, n - 1, depth + 3);
                    s.undoMove(f);
                    if (!ok) {
                        all = false;
                        break;
                    }
                }
                win = all;
            }
            s.undoMove(m);
            if (win) {
                break;
            }
        }
        if (!over()) {
            memo.put(key, win);
        }
        return win;
    }

    // Лиса ходит, нужно съесть goal гусей за n своих ходов (уже съедено got).
    private boolean capture(GameState s, int n, int goal, int got, int depth) {
        nodes++;
        if (Thread.currentThread().isInterrupted() || over() || depth > 58) {
            return false;
        }
        long key = (s.getHash() * 31 + n * 2 + 1) * 7 + got * 1000003L + goal;
        Boolean cached = memo.get(key);
        if (cached != null) {
            return cached;
        }
        MoveGenerator.getMoves(s, lists[depth]);
        boolean win = false;
        for (Move m : copy(lists[depth])) {
            int g2 = got + (m.isCapture() ? 1 : 0);
            if (g2 >= goal) {
                win = true;
                break;
            }
            if (n <= 1) {
                continue;
            }
            s.makeMove(m);
            MoveList gl = lists[depth + 1];
            MoveGenerator.getMoves(s, gl);
            boolean all = false;
            if (s.getResult(gl) == GameRules.RESULT_NONE) {
                all = true;
                for (Move gm : copy(gl)) {
                    s.makeMove(gm);
                    MoveList fl = lists[depth + 2];
                    MoveGenerator.getMoves(s, fl);
                    boolean ok = s.getResult(fl) == GameRules.RESULT_NONE && capture(s, n - 1, goal, g2, depth + 3);
                    s.undoMove(gm);
                    if (!ok) {
                        all = false;
                        break;
                    }
                }
            }
            s.undoMove(m);
            if (all) {
                win = true;
                break;
            }
        }
        if (!over()) {
            memo.put(key, win);
        }
        return win;
    }

    // Ход соперника уже сделан, человек снова ходит: можно ли решить задачу, если у него left ходов
    // (got: сколько гусей уже съедено лисой)?
    private boolean humanWins(GameState s, Puzzle p, int left, int got) {
        if (left <= 0) {
            return false;
        }
        return p.geeseHuman ? trap(s, left, 6) : capture(s, left, p.captureGoal, got, 6);
    }

    // Сколько ходов человеку нужно после этого ответа соперника (1..left), или left + 1, если не хватает.
    private int needed(GameState s, Puzzle p, int left, int got) {
        for (int k = 1; k <= left; k++) {
            if (humanWins(s, p, k, got)) {
                return k;
            }
        }
        return left + 1;
    }

    // Соперник должен ответить. Выбирает самый «вредный» ответ: тот, после которого задача не решается,
    // а если такого нет, то требующий больше всего ходов. null: перебор не уложился в лимит (играть обычным ботом).
    public Move chooseReply(GameState s, Puzzle p, int left, int got) {
        nodes = 0;
        Move best = null;
        int bestScore = -1;
        MoveList ml = new MoveList();
        MoveGenerator.getMoves(s, ml);
        for (Move x : copy(ml)) {
            if (Thread.currentThread().isInterrupted()) {
                return null;
            }
            s.makeMove(x);
            MoveList nl = new MoveList();
            MoveGenerator.getMoves(s, nl);
            int score;
            if (s.getResult(nl) != GameRules.RESULT_NONE) {
                score = 1000;      // партия кончилась не в пользу человека (или его цель уже невозможна)
            } else {
                score = needed(s, p, left, got);
            }
            s.undoMove(x);
            if (over()) {
                return null;
            }
            if (score > bestScore) {
                bestScore = score;
                best = x;
            }
        }
        return best;
    }

    // Человек сделал ход, соперник ещё не ответил. true: при лучшей защите соперника задачу ещё можно решить.
    // Если перебор не уложился в лимит, возвращает true (не прерываем задачу без уверенности).
    public boolean stillSolvable(GameState s, Puzzle p, int left, int got) {
        nodes = 0;
        MoveList ml = new MoveList();
        MoveGenerator.getMoves(s, ml);
        for (Move x : copy(ml)) {
            if (Thread.currentThread().isInterrupted()) {
                return true;
            }
            s.makeMove(x);
            MoveList nl = new MoveList();
            MoveGenerator.getMoves(s, nl);
            boolean ok = s.getResult(nl) == GameRules.RESULT_NONE && humanWins(s, p, left, got);
            s.undoMove(x);
            if (over()) {
                return true;
            }
            if (!ok) {
                return false;
            }
        }
        return true;
    }
}
