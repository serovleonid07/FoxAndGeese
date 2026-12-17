package frontend.graphics;

import backend.bot.*;
import backend.core.*;
import backend.modes.*;
import frontend.achievements.*;
import frontend.effects.*;
import frontend.sound.*;
import frontend.themes.*;
import frontend.ui.*;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// Наряды (скины) лисы и гуся. Обычный вид есть всегда, остальные открываются за достижения:
// за целую группу достижений (зима, дождь, сад...) или за отдельные заслуги (серия побед, золото).
// Какой наряд надет, хранится в Settings. Можно включить «подбирать по теме»: тогда на каждой теме
// надет её открытый наряд, а на остальных тот, что выбран вручную.
public final class Skins {
    public static final class Skin {
        public final String id;
        public final boolean fox;
        public final String title;
        public final String file;      // картинка в images/skins (у обычного вида в images)
        public final String need;      // условие: «group:Зима», «id:wins10», «ids:a,b,c» или «all»
        public final String hint;      // загадочная подсказка для закрытого наряда
        public final int theme;        // тема, к которой привязан наряд (или -1)
        public final boolean rare;

        Skin(String id, boolean fox, String title, String file, String need, String hint, int theme, boolean rare) {
            this.id = id;
            this.fox = fox;
            this.title = title;
            this.file = file;
            this.need = need;
            this.hint = hint;
            this.theme = theme;
            this.rare = rare;
        }
    }

    public static final String DEFAULT_FOX = "fox_classic";
    public static final String DEFAULT_GOOSE = "goose_classic";

    private static final List<Skin> ALL = new ArrayList<>();
    private static final Map<String, BufferedImage> images = new HashMap<>();
    private static boolean refreshing = false;

    static {
        add("fox_classic", true, "Классическая лиса", "fox.png", "", "", -1, false);
        add("goose_classic", false, "Классический гусь", "goose.png", "", "", -1, false);

        String winter = "Зима: слепите снеговика, и не одного.";
        add("santa_fox", true, "Новогодняя лиса", "skins/santa_fox.png", "group:Зима",
                "Те, кто лепит снеговиков, получают шапки в подарок.", Settings.THEME_WINTER, false);
        add("santa_goose", false, "Новогодний гусь", "skins/santa_goose.png", "group:Зима",
                "Снеговики делятся шапками с теми, кто с ними дружит.", Settings.THEME_WINTER, false);
        add("rain_fox", true, "Лиса под зонтом", "skins/rain_fox.png", "group:Дождь",
                "Кто дружит и с грозой, и с лужами, не промокнет.", Settings.THEME_RAIN, false);
        add("rain_goose", false, "Гусь в дождевике", "skins/rain_goose.png", "group:Дождь",
                "Дождь любит тех, кто умеет в нём гулять.", Settings.THEME_RAIN, false);
        add("flower_fox", true, "Лиса в венке", "skins/flower_fox.png", "group:Сад",
                "Сад щедр к тому, кто собрал в нём всё.", Settings.THEME_DAY, false);
        add("flower_goose", false, "Гусь в венке", "skins/flower_goose.png", "group:Сад",
                "Венок плетут из того, что растёт в саду.", Settings.THEME_DAY, false);
        add("starry_fox", true, "Звёздная лиса", "skins/starry_fox.png", "group:Вечер",
                "Ночное небо хранит наряд для знатока звёзд.", Settings.THEME_EVENING, false);
        add("starry_goose", false, "Звёздный гусь", "skins/starry_goose.png", "group:Вечер",
                "Кто умеет читать созвездия, тот одет в ночь.", Settings.THEME_EVENING, false);
        add("sunset_fox", true, "Закатная лиса", "skins/sunset_fox.png", "group:Смена суток",
                "Тому, кто видел день целиком, достаётся закат.", Settings.THEME_CYCLE, false);
        add("sunset_goose", false, "Закатный гусь", "skins/sunset_goose.png", "group:Смена суток",
                "Два цвета, как два края одного дня.", Settings.THEME_CYCLE, false);
        add("silver_fox", true, "Чернобурая лиса", "skins/silver_fox.png", "id:games25",
                "Опыт партий серебрит шерсть.", -1, false);
        add("brown_goose", false, "Бурый гусь", "skins/brown_goose.png", "id:wins10",
                "Десять побед красят перья в цвет земли.", -1, false);
        add("white_goose", false, "Белый гусь", "skins/white_goose.png", "id:puzzles5",
                "Решатель задач светлеет от мудрости.", -1, false);
        add("black_goose", false, "Чёрный гусь", "skins/black_goose.png", "id:streak3",
                "Победы подряд закаляют цвет.", -1, false);
        add("golden_fox", true, "Золотая лиса", "skins/golden_fox.png", "ids:win_f_0,win_f_1,win_f_2",
                "Лишь хитрость, побеждавшая на каждой ступени, начинает сиять.", -1, true);
        add("golden_goose", false, "Золотой гусь", "skins/golden_goose.png", "ids:win_g_0,win_g_1,win_g_2",
                "Стая, прошедшая все ступени, блестит золотом.", -1, true);
        add("crystal_fox", true, "Хрустальная лиса", "skins/crystal_fox.png", "all",
                "Когда сделано всё, остаётся лишь сиять.", -1, true);
        add("crystal_goose", false, "Хрустальный гусь", "skins/crystal_goose.png", "all",
                "Прозрачным становится тот, кто прошёл всё.", -1, true);
    }

    private static void add(String id, boolean fox, String title, String file, String need, String hint, int theme, boolean rare) {
        ALL.add(new Skin(id, fox, title, file, need, hint, theme, rare));
    }

    private Skins() {
    }

    public static List<Skin> all() {
        return ALL;
    }

    // Сколько всего нарядов, которые нужно открывать (без обычных видов).
    public static int openableCount() {
        return ALL.size() - 2;
    }

    public static boolean isDefault(Skin s) {
        return s.need.isEmpty();
    }

    public static boolean isUnlocked(Skin s) {
        String n = s.need;
        if (n.isEmpty()) {
            return true;
        }
        if (n.equals("all")) {
            return Achievements.allDoneExcept("Наряды");
        }
        if (n.startsWith("group:")) {
            return Achievements.groupDone(n.substring(6));
        }
        if (n.startsWith("id:")) {
            return Achievements.isUnlockedId(n.substring(3));
        }
        if (n.startsWith("ids:")) {
            for (String id : n.substring(4).split(",")) {
                if (!Achievements.isUnlockedId(id)) {
                    return false;
                }
            }
            return true;
        }
        return false;
    }

    public static Skin byId(String id) {
        for (Skin s : ALL) {
            if (s.id.equals(id)) {
                return s;
            }
        }
        return null;
    }

    // Наряд, надетый сейчас. Если включён подбор по теме, берём наряд текущей темы (если он открыт).
    public static Skin current(boolean fox) {
        if (Settings.isSkinAuto()) {
            int theme = Settings.getTheme();
            for (Skin s : ALL) {
                if (s.fox == fox && s.theme == theme && isUnlocked(s)) {
                    return s;
                }
            }
        }
        return chosen(fox);
    }

    // Наряд, выбранный вручную (если он ещё не открыт или не найден, обычный вид).
    public static Skin chosen(boolean fox) {
        Skin s = byId(fox ? Settings.getFoxSkin() : Settings.getGooseSkin());
        if (s == null || s.fox != fox || !isUnlocked(s)) {
            s = byId(fox ? DEFAULT_FOX : DEFAULT_GOOSE);
        }
        return s;
    }

    public static void equip(Skin s) {
        if (!isUnlocked(s)) {
            return;
        }
        if (s.fox) {
            Settings.setFoxSkin(s.id);
        } else {
            Settings.setGooseSkin(s.id);
        }
        if (!isDefault(s)) {
            Achievements.add("skin_wear", 1);
        }
    }

    // Картинка наряда (256x256) или null.
    public static synchronized BufferedImage image(Skin s) {
        BufferedImage im = images.get(s.file);
        if (im == null && !images.containsKey(s.file)) {
            im = PieceImages.load(s.file);
            images.put(s.file, im);
        }
        return im;
    }

    // Считает открытые наряды, пишет это в достижения и сообщает о новых («Новый наряд: ...»).
    public static void refresh() {
        if (refreshing) {
            return;
        }
        refreshing = true;
        try {
            int open = 0;
            for (Skin s : ALL) {
                if (!isDefault(s) && isUnlocked(s)) {
                    open++;
                    if (Achievements.get("skin_" + s.id) == 0) {
                        Achievements.set("skin_" + s.id, 1);
                        Achievements.notifySkin(s.title);
                    }
                }
            }
            Achievements.setMax("skins_open", open);
        } finally {
            refreshing = false;
        }
    }
}
