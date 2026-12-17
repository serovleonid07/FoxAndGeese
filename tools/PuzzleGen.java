import backend.core.*;

import java.util.*;

// Генератор и проверяющая программа для задач (запуск: см. README, нужен classpath с классами игры).
// Для случайных позиций перебором проверяет, что решение есть при любой защите соперника
// и что за меньшее число ходов решить нельзя. Подходящие позиции печатает строками для PuzzleBook.
public class PuzzleGen {
    static final int G = GameRules.PLAYER_GEESE;

    // ---------- Решатель ----------
    static class Solver {
        final MoveList[] lists = new MoveList[40];
        final HashMap<Long, Boolean> memo = new HashMap<>();
        long nodes = 0;
        long limit = Long.MAX_VALUE;

        Solver() {
            for (int i = 0; i < lists.length; i++) lists[i] = new MoveList();
        }

        boolean over() { return nodes > limit; }

        // Гуси ходят, у них осталось n ходов, чтобы запереть лису.
        boolean trap(GameState s, int n, int depth) {
            nodes++;
            if (over()) return false;
            long key = s.getHash() * 31 + n * 2 + 1;
            Boolean got = memo.get(key);
            if (got != null) return got;
            MoveList ms = lists[depth];
            MoveGenerator.getMoves(s, ms);
            boolean win = false;
            int cnt = ms.size();
            Move[] arr = new Move[cnt];
            for (int i = 0; i < cnt; i++) arr[i] = ms.get(i);
            for (Move m : arr) {
                s.makeMove(m);
                MoveList fl = lists[depth + 1];
                MoveGenerator.getMoves(s, fl);
                int r = s.getResult(fl);
                if (r == GameRules.RESULT_GEESE_WIN) {
                    win = true;
                } else if (r == GameRules.RESULT_NONE && n > 1) {
                    int fc = fl.size();
                    Move[] fa = new Move[fc];
                    for (int i = 0; i < fc; i++) fa[i] = fl.get(i);
                    boolean all = true;
                    for (Move f : fa) {
                        s.makeMove(f);
                        MoveList gl = lists[depth + 2];
                        MoveGenerator.getMoves(s, gl);
                        int r2 = s.getResult(gl);
                        boolean ok = r2 == GameRules.RESULT_NONE && trap(s, n - 1, depth + 3);
                        s.undoMove(f);
                        if (!ok) { all = false; break; }
                    }
                    win = all;
                }
                s.undoMove(m);
                if (win) break;
            }
            memo.put(key, win);
            return win;
        }

        // Лиса ходит, нужно съесть goal гусей за n своих ходов (уже съедено got).
        boolean capture(GameState s, int n, int goal, int got, int depth) {
            nodes++;
            if (over()) return false;
            long key = (s.getHash() * 31 + n * 2 + 1) * 7 + got * 1000003L + goal;
            Boolean memoV = memo.get(key);
            if (memoV != null) return memoV;
            MoveList ms = lists[depth];
            MoveGenerator.getMoves(s, ms);
            int cnt = ms.size();
            Move[] arr = new Move[cnt];
            for (int i = 0; i < cnt; i++) arr[i] = ms.get(i);
            boolean win = false;
            for (Move m : arr) {
                int g2 = got + (m.isCapture() ? 1 : 0);
                if (g2 >= goal) { win = true; break; }
                if (n <= 1) continue;
                s.makeMove(m);
                MoveList gl = lists[depth + 1];
                MoveGenerator.getMoves(s, gl);
                int r = s.getResult(gl);
                boolean all = false;
                if (r == GameRules.RESULT_NONE) {
                    int gc = gl.size();
                    Move[] ga = new Move[gc];
                    for (int i = 0; i < gc; i++) ga[i] = gl.get(i);
                    all = true;
                    for (Move gm : ga) {
                        s.makeMove(gm);
                        MoveList fl = lists[depth + 2];
                        MoveGenerator.getMoves(s, fl);
                        int r2 = s.getResult(fl);
                        boolean ok = r2 == GameRules.RESULT_NONE && capture(s, n - 1, goal, g2, depth + 3);
                        s.undoMove(gm);
                        if (!ok) { all = false; break; }
                    }
                }
                s.undoMove(m);
                if (all) { win = true; break; }
            }
            memo.put(key, win);
            return win;
        }

        // Сколько первых ходов приводят к победе.
        int winningFirstMoves(GameState s, boolean trap, int n, int goal) {
            MoveList ms = new MoveList();
            MoveGenerator.getMoves(s, ms);
            int cnt = ms.size();
            Move[] arr = new Move[cnt];
            for (int i = 0; i < cnt; i++) arr[i] = ms.get(i);
            int wins = 0;
            for (Move m : arr) {
                int got = m.isCapture() ? 1 : 0;
                s.makeMove(m);
                MoveList nl = new MoveList();
                MoveGenerator.getMoves(s, nl);
                int r = s.getResult(nl);
                boolean ok;
                if (trap) {
                    if (r == GameRules.RESULT_GEESE_WIN) ok = true;
                    else if (r != GameRules.RESULT_NONE || n <= 1) ok = false;
                    else ok = allReplies(s, n, goal, true, 0);
                } else {
                    if (got >= goal) ok = true;
                    else if (r != GameRules.RESULT_NONE || n <= 1) ok = false;
                    else ok = allReplies(s, n, goal, false, got);
                }
                s.undoMove(m);
                if (ok) wins++;
            }
            return wins;
        }

        boolean allReplies(GameState s, int n, int goal, boolean trap, int got) {
            MoveList rl = new MoveList();
            MoveGenerator.getMoves(s, rl);
            int c = rl.size();
            Move[] ra = new Move[c];
            for (int i = 0; i < c; i++) ra[i] = rl.get(i);
            for (Move x : ra) {
                s.makeMove(x);
                MoveList nl = new MoveList();
                MoveGenerator.getMoves(s, nl);
                int r = s.getResult(nl);
                boolean ok = r == GameRules.RESULT_NONE
                        && (trap ? trap(s, n - 1, 0) : capture(s, n - 1, goal, got, 0));
                s.undoMove(x);
                if (!ok) return false;
            }
            return true;
        }
    }

    // Наименьшее число ходов, за которое решается задача (0 — не решается за maxN).
    static int minMoves(Solver sv, String[] rows, boolean trap, int goal, int maxN) {
        for (int n = 1; n <= maxN; n++) {
            GameState s = GameState.fromRows(rows, trap ? G : GameRules.PLAYER_FOX);
            sv.memo.clear();
            sv.nodes = 0;
            boolean ok = trap ? sv.trap(s, n, 0) : sv.capture(s, n, goal, 0, 0);
            if (sv.over()) return -1;
            if (ok) return n;
        }
        return 0;
    }

    // ---------- Случайные позиции ----------
    static final boolean[][] INSIDE = new boolean[7][7];
    static {
        for (int r = 0; r < 7; r++) for (int c = 0; c < 7; c++)
            INSIDE[r][c] = (r >= 2 && r <= 4) || (c >= 2 && c <= 4);
    }

    static String[] randomRows(Random rnd, boolean trap) {
        char[][] b = new char[7][7];
        List<int[]> cells = new ArrayList<>();
        for (int r = 0; r < 7; r++) for (int c = 0; c < 7; c++) {
            b[r][c] = INSIDE[r][c] ? '.' : '#';
            if (INSIDE[r][c]) cells.add(new int[]{r, c});
        }
        int[] fox = cells.get(rnd.nextInt(cells.size()));
        b[fox[0]][fox[1]] = 'F';
        int geese = trap ? 9 + rnd.nextInt(8) : 8 + rnd.nextInt(8);
        int placed = 0;
        int tries = 0;
        while (placed < geese && tries++ < 400) {
            int[] c = cells.get(rnd.nextInt(cells.size()));
            if (b[c[0]][c[1]] != '.') continue;
            int d = Math.max(Math.abs(c[0] - fox[0]), Math.abs(c[1] - fox[1]));
            double p = trap ? (d <= 1 ? 0.95 : d == 2 ? 0.7 : 0.45) : (d <= 2 ? 0.75 : 0.4);
            if (c[0] < 2 && trap) p *= 0.5;
            if (rnd.nextDouble() < p) {
                b[c[0]][c[1]] = 'G';
                placed++;
            }
        }
        String[] rows = new String[7];
        for (int r = 0; r < 7; r++) rows[r] = new String(b[r]);
        return rows;
    }

    static String canon(String[] rows) {
        StringBuilder a = new StringBuilder(), m = new StringBuilder();
        for (String r : rows) {
            a.append(r);
            m.append(new StringBuilder(r).reverse());
        }
        String x = a.toString(), y = m.toString();
        return x.compareTo(y) <= 0 ? x : y;
    }

    // Категория: тип, ходов, цель.  Запуск: PuzzleGen секунд потоков seed  "trap:1:0:10 capture:2:2:8 ..."
    public static void main(String[] args) throws Exception {
        int seconds = Integer.parseInt(args[0]);
        int threads = Integer.parseInt(args[1]);
        long seed = Long.parseLong(args[2]);
        Map<String, Integer> quota = new LinkedHashMap<>();
        for (String q : args[3].split(" ")) {
            String[] p = q.split(":");
            quota.put(p[0] + ":" + p[1] + ":" + p[2], Integer.parseInt(p[3]));
        }
        int maxFirst = Integer.parseInt(args[4]);          // сколько побеждающих первых ходов допускаем
        Map<String, Integer> have = Collections.synchronizedMap(new LinkedHashMap<>());
        Set<String> seen = Collections.synchronizedSet(new HashSet<>());
        long end = System.currentTimeMillis() + seconds * 1000L;
        List<Thread> ts = new ArrayList<>();
        for (int t = 0; t < threads; t++) {
            final int id = t;
            Thread th = new Thread(() -> {
                Random rnd = new Random(seed * 1000 + id);
                Solver sv = new Solver();
                sv.limit = 3_000_000;
                long tested = 0;
                while (System.currentTimeMillis() < end) {
                    boolean anyLeft = false;
                    for (Map.Entry<String, Integer> e : quota.entrySet())
                        if (have.getOrDefault(e.getKey(), 0) < e.getValue()) anyLeft = true;
                    if (!anyLeft) break;
                    boolean trap = rnd.nextBoolean();
                    String[] rows = randomRows(rnd, trap);
                    String cn = canon(rows);
                    if (!seen.add(cn + trap)) continue;
                    int goal = trap ? 0 : (rnd.nextInt(3) == 0 ? 3 : 2);
                    int maxN = trap ? 4 : 4;
                    int n = minMoves(sv, rows, trap, goal, maxN);
                    tested++;
                    if (n <= 0) continue;
                    String cat = (trap ? "trap:" : "capture:") + n + ":" + goal;
                    Integer need = quota.get(cat);
                    if (need == null) continue;
                    synchronized (have) {
                        if (have.getOrDefault(cat, 0) >= need) continue;
                    }
                    GameState s = GameState.fromRows(rows, trap ? G : GameRules.PLAYER_FOX);
                    int first = sv.winningFirstMoves(s, trap, n, goal);
                    if (first < 1 || first > maxFirst) continue;
                    synchronized (have) {
                        if (have.getOrDefault(cat, 0) >= need) continue;
                        have.merge(cat, 1, Integer::sum);
                        System.out.println(cat + " " + first + " " + String.join(",", rows));
                        System.out.flush();
                    }
                }
                System.err.println("thread " + id + " tested " + tested);
            });
            th.start();
            ts.add(th);
        }
        for (Thread th : ts) th.join();
        System.err.println(have);
    }
}
