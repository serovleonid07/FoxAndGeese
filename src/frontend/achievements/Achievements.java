package frontend.achievements;

import backend.bot.*;
import backend.core.*;
import backend.modes.*;
import frontend.effects.*;
import frontend.graphics.*;
import frontend.sound.*;
import frontend.themes.*;
import frontend.ui.*;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

// Достижения. Список достижений, счётчики прогресса и всплывающее уведомление «Достижение получено».
// Прогресс хранится в файле .fox_and_geese_achievements.txt в домашней папке пользователя
// (строки вида «apples=7» — счётчики и «u=apples10» — получено), поэтому при следующем запуске
// игры достижения продолжаются с того же места. Все методы статические: вызывать можно откуда угодно.
//
// Как добавить своё достижение: добавить строку в static-блок ниже (add(...)), а в нужном месте игры
// вызвать Achievements.add("ключ", 1) (счётчик), Achievements.addBit("ключ", номер) (набор разных
// предметов: считаются разные номера) или Achievements.setMax("ключ", значение) (рекорд).
public class Achievements {
    // Одно достижение.
    public static class Def {
        public final String id;       // уникальное имя
        public final String group;    // раздел на странице достижений
        public final String title;
        public final String desc;
        public final String key;      // какой счётчик смотрим
        public final int target;      // при каком значении счётчика достижение получено
        public final boolean bits;    // true: прогресс = число разных номеров (addBit), иначе обычное число

        Def(String id, String group, String title, String desc, String key, int target, boolean bits) {
            this.id = id;
            this.group = group;
            this.title = title;
            this.desc = desc;
            this.key = key;
            this.target = target;
            this.bits = bits;
        }
    }

    public static final String[] LEVEL_GEN = {"лёгкой", "средней", "сложной"};

    private static final List<Def> ALL = new ArrayList<>();
    private static final java.util.Map<String, String> TIPS = new HashMap<>();    // как получить
    private static final java.util.Map<String, String> HINTS = new HashMap<>();   // загадка для скрытых

    private static final Map<String, Integer> counters = new HashMap<>();
    private static final Set<String> unlocked = new HashSet<>();
    private static final File FILE = new File(System.getProperty("user.home"), ".fox_and_geese_achievements.txt");
    private static boolean loaded = false;

    // Уведомления: очередь и то, что показывается сейчас.
    private static final ArrayDeque<Def> pending = new ArrayDeque<>();
    private static Def toast = null;
    private static long toastStart = 0;
    private static final long TOAST_MS = 4600;

    static {
        String g = "Сад";
        def("apples10", g, "Яблочный сбор", "Сорвать 10 яблок", "apples", 10);
        def("apples50", g, "Садовод", "Сорвать 50 яблок", "apples", 50);
        def("flowers10", g, "Букет для лисы", "Сорвать 10 цветов", "flowers", 10);
        def("flowers50", g, "Цветочная фея", "Сорвать 50 цветов", "flowers", 50);
        def("spores1", g, "Грибной чих", "Вызвать споровое облако", "spores", 1);
        def("spores10", g, "Грибник", "Вызвать споровое облако 10 раз", "spores", 10);

        g = "Живность";
        def("butterflies10", g, "Не поймать!", "Спугнуть 10 бабочек", "butterflies", 10);
        def("fireflies10", g, "Ловец светлячков", "Поймать 10 светлячков", "fireflies", 10);
        def("honk10", g, "Гусиный разговор", "Заставить гусей загоготать: щёлкнуть по бегущим гусям 10 раз", "honk", 10);
        def("honk50", g, "Гусиный король", "Щёлкнуть по бегущим гусям 50 раз", "honk", 50);
        def("yip5", g, "Лисий лай", "Щёлкнуть по бегущей лисе 5 раз", "yip", 5);
        def("flock1", g, "Переполох", "Спугнуть целую стаю гусей одним щелчком", "flock_poke", 1);
        def("lantern", g, "Фонарщик", "Светить фонариком на вечерней теме 60 секунд", "lantern_sec", 60);

        g = "Зима";
        def("snowman", g, "Снеговик", "Слепить снеговика: щёлкайте по сугробу на зимней теме", "snowman", 1);
        def("snowmen5", g, "Снежная скульптура", "Слепить 5 снеговиков", "snowmen5", 5);
        def("snowman_hi", g, "Вежливый гость", "Поздороваться со снеговиком 5 раз (щёлкнуть по готовому)", "snowman_hi", 5);

        g = "Вечер";
        def("moon1", g, "Лунная качка", "Потрясти луну: щёлкните по ней на вечерней теме", "moon", 1);
        def("moon10", g, "Укачало", "Потрясти луну 10 раз", "moon", 10);
        def("stars5", g, "Звездопад", "Уронить 5 звёзд (обычные бело-голубые)", "stars", 5);
        def("stars25", g, "Желание сбылось", "Уронить 25 звёзд", "stars", 25);
        defBits("const1", g, "Звездочёт", "Найти созвездие: щёлкните по золотой звезде", "const", 1);
        defBits("const2", g, "Звёздная карта", "Найти оба созвездия: лисы и гуся (в каждый запуск игры звёзды рисуют своё)", "const", 2);

        g = "Смена суток";
        def("cycle_day", g, "Полные сутки", "Провести целый день на теме «Смена суток» (3 минуты)", "cycle_sec", 180);
        def("sun10", g, "Солнечный зайчик", "Щёлкнуть по солнцу 10 раз", "sun_poke", 10);
        defBits("phases8", g, "Лунный календарь", "Увидеть все 8 фаз луны на теме «Смена суток»", "phases", 8);

        g = "Дождь";
        def("umbrella60", g, "Под зонтом", "Продержаться под зонтиком под дождём 60 секунд", "umbrella_sec", 60);
        def("puddles30", g, "Шлёпать по лужам", "Расплескать лужи 30 раз", "puddles", 30);
        def("thunder5", g, "Громовержец", "Вызвать 5 молний щелчком по тучам", "thunder", 5);

        g = "Партии против компьютера";
        String[] sides = {"гусей", "лисы"};
        String[] keys = {"win_g_", "win_f_"};
        for (int s = 0; s < 2; s++) {
            for (int level = 0; level < 3; level++) {
                def(keys[s] + level, g, "Победа " + sides[s] + ": " + LEVEL_GEN[level],
                        "Выиграть за " + (s == 0 ? "гусей" : "лису") + " против компьютера на " + LEVEL_GEN[level] + " сложности",
                        keys[s] + level, 1);
            }
        }
        def("wins10", g, "Победитель", "Выиграть 10 партий против компьютера", "wins", 10);
        def("streak3", g, "Тройная серия", "Выиграть 3 партии подряд", "best_streak", 3);
        def("draw1", g, "Миротворец", "Сыграть вничью с компьютером", "draws", 1);
        def("games25", g, "Ветеран", "Сыграть 25 партий против компьютера", "games", 25);
        def("wins50", g, "Грозный соперник", "Выиграть 50 партий против компьютера", "wins", 50);
        def("games100", g, "Заядлый игрок", "Сыграть 100 партий против компьютера", "games", 100);
        def("clean1", g, "Чистая победа", "Выиграть у компьютера без отмен ходов и подсказок", "clean_wins", 1);
        def("clean10", g, "Сам с усам", "Выиграть 10 партий без отмен ходов и подсказок", "clean_wins", 10);
        def("flawless", g, "Ни пера не потеряно", "Выиграть за гусей, не потеряв ни одного гуся", "flawless", 1);
        def("clean_hard", g, "Без поблажек", "Выиграть на сложном уровне без отмен и подсказок", "clean_hard", 1);
        def("long_game", g, "Марафон", "Сыграть партию длиннее 80 ходов", "long_game", 1);
        def("undo10", g, "Передумал", "Отменить ход 10 раз", "undo_used", 10);
        def("hints10", g, "Совет мудреца", "Взять 10 подсказок", "hints_used", 10);

        g = "Игра и задачи";
        def("hh1", g, "Игра с другом", "Закончить партию вдвоём с человеком", "hh_games", 1);
        defBits("puzzles5", g, "Решатель", "Решить 5 задач", "puzzles", 5);
        defBits("puzzles20", g, "Головоломщик", "Решить 20 задач", "puzzles", 20);
        defBits("puzzles40", g, "Знаток позиций", "Решить 40 задач", "puzzles", 40);
        defBits("puzzles_easy", g, "Первые шаги", "Решить все лёгкие задачи", "puzzles_l0", PuzzleBook.indicesOf(0).length);
        defBits("puzzles_med", g, "Уверенный ход", "Решить все средние задачи", "puzzles_l1", PuzzleBook.indicesOf(1).length);
        defBits("puzzles_hard", g, "Гроссмейстер", "Решить все сложные задачи", "puzzles_l2", PuzzleBook.indicesOf(2).length);
        defBits("puzzlesAll", g, "Мастер задач", "Решить все задачи", "puzzles", PuzzleBook.count());
        defBits("themes", g, "Все времена года", "Посмотреть все темы оформления", "themes", Settings.THEME_NAMES.length);

        g = "Наряды";
        def("skin_wear1", g, "Переодевание", "Надеть любой открытый наряд", "skin_wear", 1);
        def("skins1", g, "Обновка", "Открыть первый наряд", "skins_open", 1);
        def("skins6", g, "Гардероб", "Открыть 6 нарядов", "skins_open", 6);
        def("skins12", g, "Модник", "Открыть 12 нарядов", "skins_open", 12);
        def("skinsAll", g, "Коллекционер", "Открыть все наряды", "skins_open", Skins.openableCount());

        // ---- Подсказки «как получить» (страница «Секреты» в правилах) ----
        tip("apples10", "Выберите тему «День», «Смена суток» или «Дождь» и щёлкайте по яблокам на деревьях по краям окна. Сорванные яблоки со временем вырастают снова.");
        tip("apples50", "То же самое, что «Яблочный сбор», только дольше: яблоки отрастают, так что можно собирать по кругу.");
        tip("flowers10", "На лугу в дневных темах растут цветы. Щёлкните по цветку, и он будет сорван (потом вырастет снова).");
        tip("flowers50", "Цветы отрастают, поэтому можно собирать их по кругу на любой дневной теме.");
        tip("spores1", "Щёлкните по красному грибу с белыми пятнами у кромки луга: он выпустит облачко спор.");
        tip("spores10", "Грибов два, но они чихают каждый раз. Щёлкайте по ним и по тому, и по другому.");
        tip("butterflies10", "Тема «День» (или «Смена суток» днём): наведите курсор на бабочку и щёлкните. Спугнуть нужно именно 10 штук.");
        tip("fireflies10", "Тема «Вечер» (или «Смена суток» ночью): светлячки летают в темноте. Щёлкните по светящейся точке.");
        tip("lantern", "Тема «Вечер»: двигайте курсор, он светит как фонарик. Секунды считаются, пока вы водите мышью по экрану.");
        tip("snowman", "Тема «Зима»: щёлкните по сугробу на лугу. Каждый следующий щелчок по снеговику достраивает очередную часть, всего их пять.");
        tip("snowmen5", "Лепите снеговиков на зимней теме. На лугу помещается не больше трёх снеговиков одновременно.");
        tip("snowman_hi", "Готовый снеговик на зимней теме любит внимание: щёлкайте по нему.");
        tip("moon1", "Тема «Вечер» (или ночь в «Смене суток»): щёлкните по луне, и она закачается.");
        tip("moon10", "Продолжайте трясти луну. Достаточно любого числа щелчков по ней, набрать надо 10.");
        tip("stars5", "Вечером щёлкайте по бело-голубым звёздам: они падают. Золотые звёзды не падают, они рисуют созвездия.");
        tip("stars25", "Продолжайте ронять бело-голубые звёзды, пока не наберётся 25.");
        tip("const1", "Щёлкните по золотой звезде на вечернем небе: на пару секунд появится созвездие.");
        tip("const2", "В одной игре звёзды рисуют только одно созвездие, лису или гуся. Чтобы увидеть второе, закройте игру и запустите её заново.");
        tip("hh1", "Играть → Против человека: сыграйте партию до конца с другом за одним компьютером.");
        tip("honk10", "На любой теме с включёнными эффектами по траве иногда пробегают гуси. Щёлкните по бегущему гусю: он загогочет, подпрыгнет и побежит быстрее.");
        tip("honk50", "Продолжайте пугать гусей. Каждый щелчок по гусю считается, даже если бежит стая.");
        tip("yip5", "Иногда по лугу бежит лиса (одна или за гусем). Щёлкните по ней, пока не убежала.");
        tip("flock1", "Дождитесь большой стаи гусей (пять и больше) и щёлкните по любому из них: вся стая подпрыгнет.");
        tip("wins50", "Выигрывайте у компьютера: считаются все уровни и обе стороны.");
        tip("games100", "Сыграйте 100 партий против компьютера, результат не важен.");
        tip("clean1", "Выиграйте у компьютера, ни разу не нажав «Отмена хода» и «Подсказка» за всю партию.");
        tip("clean10", "Десять побед без отмен ходов и подсказок. Победы за разные стороны и уровни складываются.");
        tip("flawless", "Играйте за гусей и победите (заприте лису), не потеряв ни одного гуся.");
        tip("clean_hard", "Сложный уровень, любая сторона: победа без единой отмены и подсказки.");
        tip("long_game", "Сыграйте партию против компьютера, в которой сделано 80 и больше ходов. Подойдёт осторожная игра с обеих сторон.");
        tip("undo10", "Нажмите «Отмена хода» (Ctrl+Z) в партиях 10 раз. Считается за все партии.");
        tip("hints10", "Нажмите «Подсказка» 10 раз за все партии (считаются только показанные).");
        tip("puzzles20", "Играть → Задачи: решите любые 20 задач.");
        tip("puzzles40", "Играть → Задачи: решите любые 40 задач.");
        tip("puzzles_easy", "Играть → Задачи → «Лёгкие»: решите все задачи этого уровня.");
        tip("puzzles_med", "Играть → Задачи → «Средние»: решите все задачи этого уровня.");
        tip("puzzles_hard", "Играть → Задачи → «Сложные»: решите все задачи этого уровня. Здесь придётся считать на несколько ходов вперёд.");
        tip("puzzles5", "Играть → Задачи: решите любые 5 задач.");
        tip("puzzlesAll", "Играть → Задачи: решите все задачи подряд, включая самые трудные.");
        tip("themes", "Откройте каждую тему хотя бы раз: меню → Тема, или пункт «Тема» в игровом окне.");
        tip("wins10", "Выигрывайте у компьютера на любых уровнях и за любую сторону. Считаются победы за все запуски.");
        tip("streak3", "Выиграйте у компьютера три партии подряд: проигрыш прерывает серию.");
        tip("draw1", "Сыграйте партию против компьютера, которая закончится вничью.");
        tip("games25", "Сыграйте 25 партий против компьютера. Результат не важен.");
        tip("umbrella60", "Тема «Дождь»: двигайте курсор, это зонтик. Секунды идут, пока капли попадают в него.");
        tip("puddles30", "Тема «Дождь»: щёлкайте по лужам на лугу. Всплеск сопровождается звуком.");
        tip("thunder5", "Тема «Дождь»: щёлкните по тучам вверху экрана, и ударит молния.");
        tip("cycle_day", "Выберите тему «Смена суток» и подождите: сутки идут 3 минуты. Время считается, пока тема включена.");
        tip("sun10", "Тема «Смена суток»: днём щёлкайте по солнцу на небе, оно разбрасывает искры.");
        tip("phases8", "Тема «Смена суток»: каждые сутки луна в новой фазе. Дождитесь всех восьми, от новолуния до старой луны.");
        tip("skin_wear1", "Меню → Наряды: щёлкните по открытому наряду, и он будет надет.");
        tip("skins1", "Наряды открываются за достижения: например, за все достижения одной темы. Смотрите раздел «Наряды».");
        tip("skins6", "Открывайте наряды: за группы достижений, за победы и серии. Подсказки в разделе «Наряды».");
        tip("skins12", "Двенадцать нарядов: нужны почти все темы и несколько побед. Подсказки в разделе «Наряды».");
        tip("skinsAll", "Откройте все наряды, в том числе золотые и хрустальные.");
        for (int s = 0; s < 2; s++) {
            for (int level = 0; level < 3; level++) {
                tip((s == 0 ? "win_g_" : "win_f_") + level, "Играть → Против компьютера: выберите «"
                        + (s == 0 ? "Гуси" : "Лиса") + "» и уровень " + LEVEL_GEN[level] + ", затем выиграйте партию.");
            }
        }

        // ---- Скрытые достижения (условие и прогресс не видны, пока не получены) ----
        secret("flock1", "Когда по лугу бежит много гусей, достаточно напугать одного.");
        secret("clean_hard", "Самые трудные победы делаются без чужой помощи.");
        secret("long_game", "Иногда партия тянется дольше, чем ожидаешь.");
        secret("flawless", "Хороший пастух не теряет ни одного гуся.");
        secret("puzzles_hard", "Для самых трудных задач нужны терпение и тетрадка.");
        secret("snowman_hi", "Снеговики любят, когда с ними здороваются.");
        secret("moon10", "Луну лучше не тревожить слишком часто.");
        secret("stars25", "Загадывайте желания: небо щедрое.");
        secret("const2", "Звёзды рисуют разное, если начать заново.");
        secret("thunder5", "Тучи копят силу, а вы умеете их рассердить.");
        secret("spores10", "Грибы обидчивы: чем чаще трогать, тем щедрее чихают.");
        secret("draw1", "Иногда лучший результат: ни победа, ни поражение.");
        secret("phases8", "Луна меняет облик с каждыми сутками.");
        secret("skins12", "Гардероб любит тех, кто не скупится на подвиги.");
        secret("skinsAll", "Собрать всё до последнего.");
        secret("puzzlesAll", "У каждой задачи есть решение. У каждой.");
    }

    // Скрытое достижение: пока не получено, условие и прогресс не показываются, только загадка-подсказка.
    private static void secret(String id, String hint) {
        HINTS.put(id, hint);
    }

    private static void tip(String id, String text) {
        TIPS.put(id, text);
    }

    public static boolean isHidden(Def d) {
        return HINTS.containsKey(d.id);
    }

    // Подробная подсказка, как получить достижение (страница «Секреты»).
    public static String tip(Def d) {
        String t = TIPS.get(d.id);
        return t != null ? t : d.desc;
    }

    // Загадка для скрытого достижения.
    public static String hint(Def d) {
        return HINTS.getOrDefault(d.id, "");
    }

    private static void def(String id, String group, String title, String desc, String key, int target) {
        ALL.add(new Def(id, group, title, desc, key, target, false));
    }

    private static void defBits(String id, String group, String title, String desc, String key, int target) {
        ALL.add(new Def(id, group, title, desc, key, target, true));
    }

    // ---------- Чтение списка и прогресса ----------

    public static List<Def> all() {
        return ALL;
    }

    // Текущее значение прогресса (не больше цели).
    public static int progress(Def d) {
        load();
        int value = counters.getOrDefault(d.key, 0);
        if (d.bits) {
            value = Integer.bitCount(value);
            if (d.key.equals("puzzles")) {
                value += Integer.bitCount(counters.getOrDefault("puzzles_2", 0));   // задачи с номерами от 30 хранятся во втором наборе
            }
        }
        return Math.min(value, d.target);
    }

    public static boolean isUnlocked(Def d) {
        load();
        return unlocked.contains(d.id);
    }

    public static int unlockedCount() {
        load();
        int n = 0;
        for (Def d : ALL) {
            if (unlocked.contains(d.id)) {
                n++;
            }
        }
        return n;
    }

    // ---------- Изменение прогресса ----------

    // Увеличивает счётчик на n.
    public static void add(String key, int n) {
        load();
        counters.merge(key, n, Integer::sum);
        afterChange(key);
    }

    // Запоминает «предмет» с номером bit (0..30) в наборе key; прогресс = сколько разных предметов.
    public static void addBit(String key, int bit) {
        load();
        if (bit >= 30) {
            key = key + "_2";
            bit -= 30;
        }
        int old = counters.getOrDefault(key, 0);
        int now = old | (1 << bit);
        if (now == old) {
            return;
        }
        counters.put(key, now);
        afterChange(key);
    }

    // Один раз сверяет решённые задачи с достижениями (нужно тем, кто решал задачи до появления уровней).
    public static void syncPuzzles() {
        load();
        boolean changed = false;
        int[] posInLevel = new int[3];
        int[] order = new int[PuzzleBook.count()];
        for (int level = 0; level < 3; level++) {
            int[] list = PuzzleBook.indicesOf(level);
            for (int pos = 0; pos < list.length; pos++) {
                int i = list[pos];
                if (Settings.isPuzzleSolved(i)) {
                    changed |= setBitQuiet("puzzles", i);
                    changed |= setBitQuiet("puzzles_l" + level, pos);
                }
            }
        }
        if (changed) {
            afterChange("puzzles");
        }
    }

    private static boolean setBitQuiet(String key, int bit) {
        if (bit >= 30) {
            key = key + "_2";
            bit -= 30;
        }
        int old = counters.getOrDefault(key, 0);
        int now = old | (1 << bit);
        if (now == old) {
            return false;
        }
        counters.put(key, now);
        return true;
    }

    // Рекорд: счётчик становится value, если оно больше прежнего.
    public static void setMax(String key, int value) {
        load();
        if (value > counters.getOrDefault(key, 0)) {
            counters.put(key, value);
            afterChange(key);
        }
    }

    // Текущее значение счётчика (0, если его ещё нет).
    public static int get(String key) {
        load();
        return counters.getOrDefault(key, 0);
    }

    // Просто записывает значение (например, текущую серию побед).
    public static void set(String key, int value) {
        load();
        if (counters.getOrDefault(key, 0) != value) {
            counters.put(key, value);
            afterChange(key);
        }
    }

    // Итог партии против компьютера. kind: Settings.WIN, LOSS или DRAW.
    public static void onGameResult(boolean humanIsGeese, int level, int kind, int undos, int hints,
                                    boolean allGeeseAlive, int moves) {
        add("games", 1);
        if (moves >= 80) {
            set("long_game", 1);
        }
        if (kind == Settings.WIN) {
            if (undos == 0 && hints == 0) {
                add("clean_wins", 1);
                if (level == 2) {
                    set("clean_hard", 1);
                }
            }
            if (humanIsGeese && allGeeseAlive) {
                set("flawless", 1);
            }
            add((humanIsGeese ? "win_g_" : "win_f_") + level, 1);
            add("wins", 1);
            load();
            int streak = counters.getOrDefault("streak", 0) + 1;
            set("streak", streak);
            setMax("best_streak", streak);
        } else {
            set("streak", 0);
            if (kind == Settings.DRAW) {
                add("draws", 1);
            }
        }
    }

    // Сбрасывает весь прогресс (пока в игре нет кнопки, оставлено для отладки и будущих настроек).
    public static void resetAll() {
        load();
        counters.clear();
        unlocked.clear();
        save();
    }

    // Проверяем достижения, у которых изменился счётчик.
    // Все ли достижения получены в данной группе.
    public static boolean groupDone(String group) {
        load();
        boolean any = false;
        for (Def d : ALL) {
            if (d.group.equals(group)) {
                any = true;
                if (!unlocked.contains(d.id)) {
                    return false;
                }
            }
        }
        return any;
    }

    // Все ли достижения получены, кроме одной группы.
    public static boolean allDoneExcept(String group) {
        load();
        for (Def d : ALL) {
            if (!d.group.equals(group) && !unlocked.contains(d.id)) {
                return false;
            }
        }
        return true;
    }

    public static boolean isUnlockedId(String id) {
        load();
        return unlocked.contains(id);
    }

    // Всплывающее уведомление о новом наряде.
    public static void notifySkin(String title) {
        synchronized (pending) {
            pending.add(new Def("__skin", "__skin", "Новый наряд: " + title, "Загляните в «Наряды» в главном меню", "", 1, false));
        }
    }

    private static void afterChange(String key) {
        for (Def d : ALL) {
            if (d.key.equals(key) && !unlocked.contains(d.id) && progress(d) >= d.target) {
                unlocked.add(d.id);
                Sounds.play("achievement");
                synchronized (pending) {
                    pending.add(d);
                }
            }
        }
        save();
        Skins.refresh();        // новое достижение могло открыть наряд (а наряды сами считаются в достижениях)
    }

    // ---------- Файл ----------

    private static void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        if (!FILE.exists()) {
            return;
        }
        try (BufferedReader reader = new BufferedReader(new FileReader(FILE))) {
            String line;
            while ((line = reader.readLine()) != null) {
                int eq = line.indexOf('=');
                if (eq <= 0) {
                    continue;
                }
                String name = line.substring(0, eq).trim();
                String value = line.substring(eq + 1).trim();
                if (name.equals("u")) {
                    unlocked.add(value);
                } else {
                    try {
                        counters.put(name, Integer.parseInt(value));
                    } catch (NumberFormatException e) {
                        // испорченная строка: пропускаем
                    }
                }
            }
        } catch (IOException e) {
            // не страшно: начнём с нуля
        }
    }

    private static void save() {
        try (FileWriter writer = new FileWriter(FILE)) {
            StringBuilder text = new StringBuilder();
            for (Map.Entry<String, Integer> e : counters.entrySet()) {
                text.append(e.getKey()).append('=').append(e.getValue()).append('\n');
            }
            for (String id : unlocked) {
                text.append("u=").append(id).append('\n');
            }
            writer.write(text.toString());
        } catch (IOException e) {
            // не страшно
        }
    }

    // ---------- Всплывающее уведомление ----------

    // Рисует уведомление «Достижение получено» сверху по центру. width — ширина окна.
    // Вызывается при каждой перерисовке; когда уведомлений нет, ничего не рисует.
    public static void paintToast(Graphics2D g0, int width) {
        long now = System.currentTimeMillis();
        if (toast != null && now - toastStart > TOAST_MS) {
            toast = null;
        }
        if (toast == null) {
            synchronized (pending) {
                toast = pending.poll();
            }
            if (toast == null) {
                return;
            }
            toastStart = now;
        }
        double t = now - toastStart;
        double slide = Math.min(1, t / 350.0);                    // выезжает сверху
        double fade = t > TOAST_MS - 450 ? Math.max(0, (TOAST_MS - t) / 450.0) : 1;
        slide = 1 - Math.pow(1 - slide, 3);

        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        Font head = MenuStyle.font(Font.BOLD, 12);
        Font title = MenuStyle.font(Font.BOLD, 17);
        Font desc = MenuStyle.font(Font.PLAIN, 13);
        int boxW = Math.max(300, Math.min(width - 20, 360));
        int boxH = 74;
        int x = (width - boxW) / 2;
        int y = (int) (-boxH + (boxH + 14) * slide);
        float alpha = (float) fade;
        g.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, alpha));
        g.setColor(new Color(0, 0, 0, 60));
        g.fill(new RoundRectangle2D.Double(x + 2, y + 4, boxW, boxH, 20, 20));
        g.setColor(new Color(0x3B342B));
        g.fill(new RoundRectangle2D.Double(x, y, boxW, boxH, 20, 20));
        g.setColor(new Color(0xF2C14E));
        g.setStroke(new BasicStroke(2f));
        g.draw(new RoundRectangle2D.Double(x + 1, y + 1, boxW - 2, boxH - 2, 20, 20));
        drawMedal(g, x + 12, y + 12, 50, true);
        g.setColor(new Color(0xF2C14E));
        g.setFont(head);
        g.drawString(toast.group.equals("__skin") ? "НОВЫЙ НАРЯД" : "ДОСТИЖЕНИЕ ПОЛУЧЕНО", x + 72, y + 24);
        g.setColor(Color.WHITE);
        g.setFont(title);
        g.drawString(fit(g, toast.title, boxW - 86), x + 72, y + 44);
        g.setColor(new Color(0xD8D0C0));
        g.setFont(desc);
        g.drawString(fit(g, toast.desc, boxW - 86), x + 72, y + 63);
        g.dispose();
    }

    // Обрезает текст многоточием, чтобы он поместился в ширину w.
    private static String fit(Graphics2D g, String text, int w) {
        FontMetrics fm = g.getFontMetrics();
        if (fm.stringWidth(text) <= w) {
            return text;
        }
        String s = text;
        while (s.length() > 1 && fm.stringWidth(s + "…") > w) {
            s = s.substring(0, s.length() - 1);
        }
        return s + "…";
    }

    // Рисует медаль (кружок с звездой): золотую или серую.
    public static void drawMedal(Graphics2D g0, int x, int y, int size, boolean gold) {
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        Color outer = gold ? new Color(0xE0A82E) : new Color(0xB5ADA0);
        Color inner = gold ? new Color(0xFFD866) : new Color(0xD9D3C7);
        Color star = gold ? new Color(0xFFF6D6) : new Color(0xEFEBE3);
        g.setColor(outer);
        g.fill(new Ellipse2D.Double(x, y, size, size));
        g.setColor(inner);
        g.fill(new Ellipse2D.Double(x + size * 0.08, y + size * 0.08, size * 0.84, size * 0.84));
        g.setColor(star);
        java.awt.geom.Path2D.Double path = new java.awt.geom.Path2D.Double();
        double cx = x + size / 2.0;
        double cy = y + size / 2.0 + size * 0.02;
        for (int i = 0; i < 10; i++) {
            double ang = -Math.PI / 2 + i * Math.PI / 5;
            double r = (i % 2 == 0 ? 0.30 : 0.13) * size;
            double px = cx + Math.cos(ang) * r;
            double py = cy + Math.sin(ang) * r;
            if (i == 0) {
                path.moveTo(px, py);
            } else {
                path.lineTo(px, py);
            }
        }
        path.closePath();
        g.fill(path);
        g.dispose();
    }
}
