package frontend.effects;

import backend.bot.*;
import backend.core.*;
import backend.modes.*;
import frontend.achievements.*;
import frontend.graphics.*;
import frontend.sound.*;
import frontend.themes.*;
import frontend.ui.*;

import java.awt.AWTEvent;
import java.awt.BasicStroke;
import java.awt.GradientPaint;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.event.MouseEvent;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.image.BufferedImage;
import java.util.Random;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

// Живые эффекты поверх фона (у каждой темы свои):
//   День:  яблоки на дереве можно срывать (падают, отскакивают и лежат на траве, потом вырастают снова),
//          цветы на лугу можно срывать, грибы выпускают споры, по дереву можно ударить: посыплются листья,
//          летают бабочки (убегают от курсора).
//   Вечер: всё то же самое, только вместо бабочек светлячки, а фон затемнён: светит «фонарик» у курсора.
//   Зима:  идёт снег (курсор разгоняет снежинки ветром), по деревьям можно ударить: упадёт снег,
//          щелчок по полю выпускает облачко снежинок.
// Фон — квадратная картинка, растянутая на окно (см. BackgroundImage). Всё, что привязано к картинке
// (кроны, кусты, место яблок и цветов), считаем в «координатах фона» (0..1000) и переводим в пиксели окна.
// Яблоки, цветы и грибы — отдельный слой, который рисуется кодом поверх фона. Фон они не меняют,
// поэтому сорванное просто исчезает, а при замене картинок достаточно поправить координаты вверху файла.
// Эффект рисуется в две стадии: paintBack (сразу после фона, под полем) и paintFront (поверх всего).
// Использование: создать new ThemeEffects(панель, фон), вызывать paintBack/paintFront из рисования панели,
// а щелчки мыши по свободным местам передавать в click(x, y). hit(x, y) говорит, нужна ли «рука».
public class ThemeEffects {
    // ---------- Что есть на картинке (координаты фона: по высоте 0..1000, по ширине 0..1778) ----------
    // Фон широкий (16:9). Деревья, кусты и грибы стоят по краям: слева как были, справа сдвинуты на RIGHT.
    public static final int BG_W = 1778;
    public static final int RIGHT = 778;
    // Крупные деревья: {центр x, центр y, радиус x, радиус y} эллипса кроны.
    private static final double[][] CROWNS = {{155, 305, 160, 135}, {850 + RIGHT, 295, 140, 115}};
    // Места, где на кроне может появиться яблоко (рисуются отдельным слоем поверх фона). Мест больше, чем яблок:
    // на каждом дереве одновременно растёт не больше APPLE_MAX, а где именно, решает случай.
    private static final int APPLE_SLOTS_PER_TREE = 22;
    private static final int APPLE_MAX = 10;                  // сколько яблок может висеть на одном дереве
    private static final int[] APPLE_X = new int[APPLE_SLOTS_PER_TREE * 2];
    private static final int[] APPLE_Y = new int[APPLE_SLOTS_PER_TREE * 2];
    private static final int[] APPLE_TREE = new int[APPLE_SLOTS_PER_TREE * 2];

    static {
        Random r = new Random(3);
        double[][] area = {{155, 305, 98, 90}, {850 + RIGHT, 295, 86, 82}};      // где на кроне помещаются яблоки
        for (int t = 0; t < 2; t++) {
            int n = 0;
            int guard = 0;
            while (n < APPLE_SLOTS_PER_TREE && guard++ < 4000) {
                double a = r.nextDouble() * 6.283;
                double d = Math.sqrt(r.nextDouble());
                int x = (int) Math.round(area[t][0] + Math.cos(a) * d * area[t][2]);
                int y = (int) Math.round(area[t][1] + Math.sin(a) * d * area[t][3]);
                boolean ok = true;
                for (int j = 0; j < n; j++) {
                    int k = t * APPLE_SLOTS_PER_TREE + j;
                    if (Math.hypot(x - APPLE_X[k], y - APPLE_Y[k]) < 30) {
                        ok = false;
                        break;
                    }
                }
                if (ok) {
                    int k = t * APPLE_SLOTS_PER_TREE + n;
                    APPLE_X[k] = x;
                    APPLE_Y[k] = y;
                    APPLE_TREE[k] = t;
                    n++;
                }
            }
            for (; n < APPLE_SLOTS_PER_TREE; n++) {      // на случай нехватки места: повторяем последнее
                int k = t * APPLE_SLOTS_PER_TREE + n;
                APPLE_X[k] = APPLE_X[k - 1];
                APPLE_Y[k] = APPLE_Y[k - 1];
                APPLE_TREE[k] = t;
            }
        }
    }
    private static final double APPLE_R = 9.5;
    // Кусты на лугу: {центр x, центр y, радиус x, радиус y}. Цветы там не растут.
    private static final double[][] BUSHES = {{55, 640, 70, 52}, {118, 835, 98, 68}, {972 + RIGHT, 640, 70, 50}, {876 + RIGHT, 848, 90, 62}};
    // Грибы (отдельный слой): {левый, верхний, правый, нижний}.
    private static final int[][] MUSHROOMS = {{150, 700, 195, 740}, {795 + RIGHT, 715, 840 + RIGHT, 755}};
    // Луг, где растут цветы (по вертикали).
    private static final int MEADOW_TOP = 585;
    private static final int MEADOW_BOTTOM = 930;
    private static final int FLOWER_COUNT = 150;          // мест, где может вырасти цветок
    private static final int FLOWER_MAX = 42;             // сколько цветов растёт одновременно
    private static final int[] FLOWER_COLORS = {0xE8403C, 0xF4D03F, 0xFFFFFF, 0xF08CC8, 0x6AA8F0, 0xB070E0};

    private static final int SLOT_REST_MS = 9000;         // сколько место после сорванного яблока/цветка не занимается снова
    private static final int APPLE_REST_MS = 14000;       // сколько яблоко лежит на траве

    private static final int[] BUTTERFLY_COLORS = {0xF28C28, 0x4FA3E0, 0xE86AA6, 0xF2D13B};
    private static final int[] LEAF_COLORS = {0x5FA84A, 0x7BC258, 0x4E9A45, 0x8CCB5E};

    // Виды частиц.
    private static final int P_SPARK = 0;   // светящаяся точка (искры, лепестки)
    private static final int P_LEAF = 1;    // листок: качается и падает
    private static final int P_SNOW = 2;    // комок снега или снежинка
    private static final int P_SPORE = 3;   // спора гриба: медленно поднимается
    private static final int P_PUFF = 4;    // мягкий клуб облака спор: растёт и тает

    private final JComponent host;
    private final BackgroundImage background;
    private final Random rnd = new Random();
    private final Runners runners = new Runners();
    private final Timer timer = new Timer(25, e -> tick());

    // Размеры окна и положение фона в нём.
    private int w = 0;
    private int h = 0;
    private int ox = 0;
    private int oy = 0;
    private double s = 1;            // пикселей окна на одну единицу координат фона (1000 единиц = высота картинки)
    private double uiScale = 1;      // масштаб мелких деталей (бабочки, снежинки)
    private int lastW = 0;
    private int lastH = 0;

    // Тема и картинка.
    private int theme = -1;          // тема эффектов: для «Смены суток» это день или вечер по времени суток
    private final RainEffect rain = new RainEffect();
    private int baseTheme = -1;      // тема, выбранная в настройках
    private BufferedImage orig = null;
    private int[] pix = null;        // пиксели исходной картинки
    private int pw = 0;
    private int ph = 0;
    private double k = 1;            // пикселей картинки на единицу координат фона
    private boolean initDone = false;

    private long lastNanos = 0;
    private double time = 0;

    // Мышь (в координатах панели).
    private double mx = -1000;
    private double my = -1000;
    private double pmx = -1000;
    private double pmy = -1000;
    private double mvx = 0;          // скорость мыши, пикселей в секунду
    private double mvy = 0;
    private boolean hasMouse = false;
    private long lastMoveMs = 0;      // когда мышь двигалась в последний раз
    private double cycleAcc = 0;      // секунды на теме «Смена суток» (для достижения)
    private double lanternAcc = 0;    // накоплено секунд работы фонарика (для достижения)

    // ---------- Яблоки ----------
    private final boolean[] appleGone = new boolean[APPLE_X.length];
    private final long[] appleRegrow = new long[APPLE_X.length];     // до какого времени место отдыхает
    private final long[] appleBorn = new long[APPLE_X.length];       // когда яблоко выросло (для плавного роста)
    private final long[] nextAppleAt = new long[2];                  // когда на дереве вырастет следующее яблоко

    private static final int FALL_MAX = 16;
    private final int[] fallState = new int[FALL_MAX];     // 0 нет, 1 падает, 2 лежит
    private final double[] fallX = new double[FALL_MAX];
    private final double[] fallY = new double[FALL_MAX];
    private final double[] fallVx = new double[FALL_MAX];
    private final double[] fallVy = new double[FALL_MAX];
    private final double[] fallGround = new double[FALL_MAX];
    private final double[] fallRot = new double[FALL_MAX];
    private final double[] fallSpin = new double[FALL_MAX];
    private final int[] fallBounces = new int[FALL_MAX];
    private final long[] fallRestStart = new long[FALL_MAX];

    // ---------- Цветы (отдельный слой поверх луга) ----------
    private final double[] flX = new double[FLOWER_COUNT];
    private final double[] flY = new double[FLOWER_COUNT];       // у основания стебля
    private final int[] flColor = new int[FLOWER_COUNT];
    private final int[] flKind = new int[FLOWER_COUNT];          // 0 ромашка, 1 космея, 2 мак, 3 василёк, 4 лютик
    private final boolean[] flGone = new boolean[FLOWER_COUNT];
    private final long[] flRegrow = new long[FLOWER_COUNT];
    private final long[] flBorn = new long[FLOWER_COUNT];
    private boolean flowersBuilt = false;
    private long nextFlowerAt = 0;

    // ---------- Частицы ----------
    private static final int PART_MAX = 500;
    private final double[] px = new double[PART_MAX];
    private final double[] py = new double[PART_MAX];
    private final double[] pvx = new double[PART_MAX];
    private final double[] pvy = new double[PART_MAX];
    private final double[] pgrav = new double[PART_MAX];
    private final double[] plife = new double[PART_MAX];
    private final double[] pmax = new double[PART_MAX];
    private final double[] psize = new double[PART_MAX];
    private final double[] prot = new double[PART_MAX];
    private final double[] pspin = new double[PART_MAX];
    private final int[] ptype = new int[PART_MAX];
    private final int[] pcolor = new int[PART_MAX];

    // ---------- Снег ----------
    private static final int SNOW_COUNT = 240;
    private final double[] sx = new double[SNOW_COUNT];
    private final double[] sy = new double[SNOW_COUNT];
    private final double[] sDepth = new double[SNOW_COUNT];   // 0 далеко (мелкая и медленная) ... 1 близко
    private final double[] sPhase = new double[SNOW_COUNT];
    private final double[] sPushX = new double[SNOW_COUNT];   // добавка скорости от ветра мыши
    private final double[] sPushY = new double[SNOW_COUNT];

    // ---------- Снеговики (зимняя тема; общие для меню и игры) ----------
    private static final int SM_MAX = 3;
    private static final int SM_STAGES = 5;       // 1 низ, 2 середина, 3 голова, 4 шляпа и лицо, 5 шарф, пуговицы, руки
    private static final double SNOW_TOP = 575;   // сугробы, где можно лепить (координаты фона)
    private static final double SNOW_BOTTOM = 935;
    private static final double[] smX = new double[SM_MAX];
    private static final double[] smY = new double[SM_MAX];            // у основания
    private static final int[] smStage = new int[SM_MAX];
    private static final long[] smStageAt = new long[SM_MAX];
    private static final long[] smWiggleAt = new long[SM_MAX];
    private static final long[] smBorn = new long[SM_MAX];

    // ---------- Ночное небо (вечерняя тема): луна, звёзды, созвездия ----------
    // Какое созвездие рисуют «магические» звёзды в этом запуске игры: 0 лиса, 1 гусь (выбирается случайно при запуске).
    // Какое созвездие рисуют золотые звёзды в этом запуске. Выбор случайный, но не повторяет прошлый запуск
    // слишком часто (иначе одно и то же созвездие может выпадать подряд много раз).
    private static final int CONSTELLATION = pickConstellation();

    private static int pickConstellation() {
        int last = Achievements.get("lastcon") - 1;           // 0 или 1; -1, если запусков ещё не было
        java.security.SecureRandom sr = new java.security.SecureRandom();
        int pick = sr.nextInt(2);
        if (last >= 0 && sr.nextInt(100) < 65) {
            pick = 1 - last;                                   // чаще показываем другое, чем в прошлый раз
        }
        Achievements.set("lastcon", pick + 1);
        return pick;
    }
    private static final String[] CONSTELLATION_NAMES = {"Созвездие Лисы", "Созвездие Гуся"};
    // Точки созвездий в квадрате 0..1 и соединения между ними.
    private static final double[][][] CON_POINTS = {
        {{0.10, 0.00}, {0.28, 0.34}, {0.50, 0.28}, {0.72, 0.34}, {0.90, 0.00}, {0.98, 0.52}, {0.50, 1.00}, {0.02, 0.52},
         {0.32, 0.58}, {0.68, 0.58}},
        {{0.98, 0.16}, {0.86, 0.08}, {0.72, 0.24}, {0.62, 0.46}, {0.35, 0.44}, {0.04, 0.58}, {0.22, 0.74}, {0.52, 0.92},
         {0.82, 0.74}, {0.78, 0.50}, {0.82, 0.28}}};
    private static final int[][][] CON_EDGES = {
        {{0, 1}, {1, 2}, {2, 3}, {3, 4}, {4, 5}, {5, 6}, {6, 7}, {7, 0}},
        {{0, 1}, {1, 2}, {2, 3}, {3, 4}, {4, 5}, {5, 6}, {6, 7}, {7, 8}, {8, 9}, {9, 10}, {10, 0}}};
    private static final double[] CON_ASPECT = {1.0, 1.35};     // ширина / высота созвездия
    private static final int STAR_N = 70;
    private static final int STAR_MAGIC = 6;                    // сколько звёзд рисуют созвездие
    private static final double MOON_X = 1392;                  // координаты фона: правее поля и меню, левее правого дерева
    private static final double MOON_Y = 120;
    private final double[] stX = new double[STAR_N];           // положение (координаты фона)
    private final double[] stY = new double[STAR_N];
    private final int[] stState = new int[STAR_N];            // 0 светит, 1 падает, 2 нет (скоро вернётся)
    private final double[] stPhase = new double[STAR_N];
    private final long[] stBack = new long[STAR_N];            // когда звезда вернётся на небо
    private final double[] stFx = new double[STAR_N];          // падающая звезда: экранные координаты
    private final double[] stFy = new double[STAR_N];
    private final double[] stVx = new double[STAR_N];
    private final double[] stVy = new double[STAR_N];
    private final double[] stLife = new double[STAR_N];
    private long moonSwingAt = 0;
    private long conStart = 0;
    private double conCx = 0;
    private double conCy = 0;
    private int conType = 0;
    private boolean starsBuilt = false;

    // ---------- Бабочки ----------
    private static final int BUTTERFLIES = 5;
    private final double[] bx = new double[BUTTERFLIES];
    private final double[] by = new double[BUTTERFLIES];
    private final double[] bvx = new double[BUTTERFLIES];
    private final double[] bvy = new double[BUTTERFLIES];
    private final double[] btx = new double[BUTTERFLIES];
    private final double[] bty = new double[BUTTERFLIES];
    private final double[] bPhase = new double[BUTTERFLIES];
    private final double[] bNext = new double[BUTTERFLIES];
    private final double[] bFlee = new double[BUTTERFLIES];

    // ---------- Светлячки ----------
    private static final int FIREFLIES = 18;
    private final double[] fx = new double[FIREFLIES];
    private final double[] fy = new double[FIREFLIES];
    private final double[] fvx = new double[FIREFLIES];
    private final double[] fvy = new double[FIREFLIES];
    private final double[] fPhase = new double[FIREFLIES];
    private final double[] fFlash = new double[FIREFLIES];

    private double ambientTimer = 2;

    // panel — компонент, на котором рисуем (его перерисовываем по таймеру).
    public ThemeEffects(JComponent panel, BackgroundImage background) {
        this.host = panel;
        this.background = background;
        // Положение мыши берём из всех событий внутри панели (в том числе над кнопками и карточками).
        Toolkit.getDefaultToolkit().addAWTEventListener(event -> {
            if (event instanceof MouseEvent && event.getSource() instanceof Component) {
                Component source = (Component) event.getSource();
                if (host.isShowing() && SwingUtilities.isDescendingFrom(source, host)) {
                    Point p = SwingUtilities.convertPoint(source, ((MouseEvent) event).getPoint(), host);
                    mx = p.x;
                    my = p.y;
                    hasMouse = true;
                    lastMoveMs = System.currentTimeMillis();
                }
            }
        }, AWTEvent.MOUSE_MOTION_EVENT_MASK);
        timer.start();
    }

    // Фоновые звуки: какая петля нужна в этой теме. «Смена суток» плавно переходит от птиц к сверчкам.
    private void updateAmbientSound() {
        switch (baseTheme) {
            case Settings.THEME_DAY:
                Ambient.want(new String[]{"amb_day"}, new double[]{1});
                break;
            case Settings.THEME_EVENING:
                Ambient.want(new String[]{"amb_evening"}, new double[]{1});
                break;
            case Settings.THEME_WINTER:
                Ambient.want(new String[]{"amb_winter"}, new double[]{1});
                break;
            case Settings.THEME_RAIN:
                Ambient.want(new String[]{"amb_rain"}, new double[]{1});
                break;
            case Settings.THEME_CYCLE:
                double day = Math.max(0, Math.min(1, 1 - (DayCycle.night() - 0.3) / 0.4));
                Ambient.want(new String[]{"amb_day", "amb_evening"}, new double[]{day, 1 - day});
                break;
            default:
                break;
        }
    }

    // ---------- Время ----------

    // Вызывается таймером: двигает всё и просит панель перерисоваться.
    private void tick() {
        if (!host.isShowing() || host.getWidth() <= 0 || host.getHeight() <= 0) {
            lastNanos = 0;
            return;
        }
        long now = System.nanoTime();
        double dt = lastNanos == 0 ? 0.025 : Math.min(0.06, (now - lastNanos) / 1e9);
        lastNanos = now;
        update(dt);
        host.repaint();
    }

    // Один шаг анимации на dt секунд.
    void update(double dt) {
        setViewport();
        checkTheme();
        if (orig == null || w <= 0 || !Settings.isEffects()) {
            return;
        }
        time += dt;
        runners.update(dt);
        if (baseTheme == Settings.THEME_CYCLE) {
            cycleAcc += dt;
            if (cycleAcc >= 1) {
                cycleAcc -= 1;
                Achievements.add("cycle_sec", 1);
            }
        }
        if (theme == Settings.THEME_EVENING && hasMouse && System.currentTimeMillis() - lastMoveMs < 2500) {
            lanternAcc += dt;
            if (lanternAcc >= 1) {
                lanternAcc -= 1;
                Achievements.add("lantern_sec", 1);
            }
        }
        if (!initDone) {
            initTheme();
        } else if (w != lastW || h != lastH) {
            rescale();
        }
        lastW = w;
        lastH = h;

        // Скорость мыши (сглаженная).
        if (hasMouse && dt > 0) {
            double nvx = (mx - pmx) / dt;
            double nvy = (my - pmy) / dt;
            if (pmx < -500) {
                nvx = 0;
                nvy = 0;
            }
            mvx = mvx * 0.75 + nvx * 0.25;
            mvy = mvy * 0.75 + nvy * 0.25;
            pmx = mx;
            pmy = my;
        }

        if (theme == Settings.THEME_DAY) {
            updateButterflies(dt);
        } else if (theme == Settings.THEME_EVENING) {
            updateFireflies(dt);
            updateStars(dt);
        } else if (theme == Settings.THEME_RAIN) {
            rain.setView(w, h, ox, oy, s, uiScale);
            rain.update(dt, hasMouse, mx, my, lastMoveMs);
        } else {
            updateSnow(dt);
        }
        updateAmbientSound();
        updateAmbient(dt);
        updateApples(dt);
        updateFlowers();
        updateParticles(dt);
    }

    // Запоминает размеры окна и то, где лежит фон (так же, как рисует BackgroundImage).
    private void setViewport() {
        w = host.getWidth();
        h = host.getHeight();
        // Картинка растянута так, чтобы закрыть окно целиком (как в BackgroundImage.get).
        BufferedImage shape = background.getOriginal() != null ? background.getOriginal() : orig;   // берём актуальную картинку темы
        double aspect = shape != null && shape.getHeight() > 0 ? (double) shape.getWidth() / shape.getHeight() : 1.0;
        double imgH = Math.max(h, w / aspect);
        ox = (int) Math.round((w - imgH * aspect) / 2);
        oy = (int) Math.round((h - imgH) / 2);
        s = imgH / 1000.0;
        uiScale = Math.max(0.7, Math.min(1.5, s));
    }

    // В «Смене суток» эффекты берём дневные или вечерние в зависимости от времени суток.
    private static int cycleTheme() {
        return DayCycle.night() > 0.5 ? Settings.THEME_EVENING : Settings.THEME_DAY;
    }

    // Сила ночных эффектов: 1 в чистом вечере, в «Смене суток» растёт с ночью (0 на закате).
    private double nightFx() {
        if (baseTheme == Settings.THEME_CYCLE) {
            return Math.max(0, Math.min(1, (DayCycle.night() - 0.5) / 0.5));
        }
        return theme == Settings.THEME_EVENING ? 1 : 0;
    }

    // Насколько притушить цвета предметов вечером (1 — не тушить).
    private double dimF(double evening) {
        double n = baseTheme == Settings.THEME_CYCLE ? DayCycle.night() : (theme == Settings.THEME_EVENING ? 1 : 0);
        return 1 - (1 - evening) * n;
    }

    // Следит за сменой темы: загружает картинку темы и начинает эффекты с нуля.
    private void checkTheme() {
        int current = Settings.getTheme();
        BufferedImage image = background.getOriginal();
        if (current == Settings.THEME_CYCLE && baseTheme == current && image == orig) {
            theme = cycleTheme();       // сутки идут: день и вечер сменяют друг друга без сброса
            return;
        }
        if (current == baseTheme && image == orig) {
            return;
        }
        baseTheme = current;
        rain.reset();
        theme = current == Settings.THEME_CYCLE ? cycleTheme() : current;
        orig = image;
        initDone = false;
        Achievements.addBit("themes", current);
        if (orig == null) {
            pix = null;
            return;
        }
        pw = orig.getWidth();
        ph = orig.getHeight();
        k = ph / 1000.0;
        initApples();
        for (int i = 0; i < FALL_MAX; i++) {
            fallState[i] = 0;
        }
        if (!flowersBuilt) {
            buildFlowers();
        }
        initFlowers();
        for (int i = 0; i < PART_MAX; i++) {
            plife[i] = 0;
        }
    }

    // Расставляет снежинки, бабочек и светлячков по окну.
    private void initTheme() {
        initDone = true;
        buildStars();
        conStart = 0;
        moonSwingAt = 0;
        for (int i = 0; i < SNOW_COUNT; i++) {
            sx[i] = rnd.nextDouble() * w;
            sy[i] = rnd.nextDouble() * h;
            sDepth[i] = Math.pow(rnd.nextDouble(), 1.4);
            sPhase[i] = rnd.nextDouble() * 6.28;
            sPushX[i] = 0;
            sPushY[i] = 0;
        }
        for (int i = 0; i < BUTTERFLIES; i++) {
            bx[i] = rnd.nextDouble() * w;
            by[i] = rnd.nextDouble() * h;
            bvx[i] = 0;
            bvy[i] = -10;
            bPhase[i] = rnd.nextDouble() * 6.28;
            bNext[i] = 0;
            bFlee[i] = 0;
            newButterflyTarget(i);
        }
        for (int i = 0; i < FIREFLIES; i++) {
            fx[i] = rnd.nextDouble() * w;
            fy[i] = h * (0.25 + 0.75 * rnd.nextDouble());
            fvx[i] = (rnd.nextDouble() - 0.5) * 30;
            fvy[i] = (rnd.nextDouble() - 0.5) * 30;
            fPhase[i] = rnd.nextDouble() * 6.28;
            fFlash[i] = 0;
        }
        lastW = w;
        lastH = h;
    }

    // Окно изменило размер: переносим всё на новые места пропорционально.
    private void rescale() {
        if (lastW <= 0 || lastH <= 0) {
            return;
        }
        double kx = (double) w / lastW;
        double ky = (double) h / lastH;
        for (int i = 0; i < SNOW_COUNT; i++) {
            sx[i] *= kx;
            sy[i] *= ky;
        }
        for (int i = 0; i < BUTTERFLIES; i++) {
            bx[i] *= kx;
            by[i] *= ky;
            btx[i] *= kx;
            bty[i] *= ky;
        }
        for (int i = 0; i < FIREFLIES; i++) {
            fx[i] *= kx;
            fy[i] *= ky;
        }
    }

    // ---------- Перевод координат ----------

    private double screenX(double bgX) {
        return ox + bgX * s;
    }

    private double screenY(double bgY) {
        return oy + bgY * s;
    }

    // ---------- Яблоки ----------

    // Яблоко начинает падать из точки (x, y) в координатах фона.
    private void dropApple(double x, double y) {
        int slot = -1;
        for (int i = 0; i < FALL_MAX; i++) {
            if (fallState[i] == 0) {
                slot = i;
                break;
            }
        }
        if (slot < 0) {
            return;
        }
        // Куда упадёт: на луг, но так, чтобы место было видно в окне.
        double visibleTop = -oy / s;
        double visibleBottom = (h - oy) / s;
        double low = Math.max(580, visibleTop + 40);
        double high = Math.min(930, visibleBottom - 40);
        if (high < low + 20) {
            high = low + 20;
        }
        double ground = Math.max(y + 60, low + rnd.nextDouble() * (high - low));
        fallState[slot] = 1;
        fallX[slot] = x;
        fallY[slot] = y;
        fallVx[slot] = (rnd.nextDouble() - 0.5) * 60;
        fallVy[slot] = 0;
        fallGround[slot] = ground;
        fallRot[slot] = rnd.nextDouble() * 6.28;
        fallSpin[slot] = (rnd.nextDouble() - 0.5) * 8;
        fallBounces[slot] = 0;
    }

    // Срывает яблоко с дерева (номер i).
    private void pickApple(int i) {
        Achievements.add("apples", 1);
        Sounds.play("apple_pick");
        appleGone[i] = true;
        appleRegrow[i] = System.currentTimeMillis() + SLOT_REST_MS;
        dropApple(APPLE_X[i], APPLE_Y[i]);
        for (int n = 0; n < 3; n++) {
            spawn(P_LEAF, screenX(APPLE_X[i]), screenY(APPLE_Y[i]), (rnd.nextDouble() - 0.5) * 60,
                    -10 + rnd.nextDouble() * 20, 3 + rnd.nextDouble() * 2, 5 * uiScale,
                    LEAF_COLORS[rnd.nextInt(LEAF_COLORS.length)], 70);
        }
    }

    // Случайное свободное место из диапазона [from, to) или -1. Место свободно, если там ничего нет и оно отдохнуло.
    private int pickFreeSlot(int from, int to, boolean[] gone, long[] restUntil, long now) {
        int count = 0;
        int chosen = -1;
        for (int i = from; i < to; i++) {
            if (gone[i] && now >= restUntil[i]) {
                count++;
                if (rnd.nextInt(count) == 0) {      // равновероятный выбор среди свободных
                    chosen = i;
                }
            }
        }
        return chosen;
    }

    // Начальные яблоки: на каждом дереве несколько штук в случайных местах.
    private void initApples() {
        long now = System.currentTimeMillis();
        for (int i = 0; i < APPLE_X.length; i++) {
            appleGone[i] = true;
            appleRegrow[i] = 0;
            appleBorn[i] = 0;
        }
        for (int t = 0; t < 2; t++) {
            int want = APPLE_MAX - 3 + rnd.nextInt(3);
            for (int n = 0; n < want; n++) {
                int i = pickFreeSlot(t * APPLE_SLOTS_PER_TREE, (t + 1) * APPLE_SLOTS_PER_TREE, appleGone, appleRegrow, now);
                if (i >= 0) {
                    appleGone[i] = false;
                }
            }
            nextAppleAt[t] = now + 1500 + (long) (rnd.nextDouble() * 6000);
        }
    }

    // Начальные цветы: примерно две трети от лимита в случайных местах.
    private void initFlowers() {
        long now = System.currentTimeMillis();
        for (int i = 0; i < FLOWER_COUNT; i++) {
            flGone[i] = true;
            flBorn[i] = 0;
            if (flRegrow[i] != Long.MAX_VALUE) {
                flRegrow[i] = 0;
            }
        }
        for (int n = 0; n < FLOWER_MAX * 2 / 3; n++) {
            int i = pickFreeSlot(0, FLOWER_COUNT, flGone, flRegrow, now);
            if (i >= 0) {
                flGone[i] = false;
            }
        }
        nextFlowerAt = now + 1500;
    }

    // Двигает падающие яблоки и возвращает яблоки на дерево.
    private void updateApples(double dt) {
        long now = System.currentTimeMillis();
        // Новые яблоки появляются в случайных свободных местах и в случайное время, но не больше APPLE_MAX на дерево.
        for (int t = 0; t < 2; t++) {
            if (now < nextAppleAt[t]) {
                continue;
            }
            nextAppleAt[t] = now + 2500 + (long) (rnd.nextDouble() * 9000);
            int present = 0;
            for (int i = t * APPLE_SLOTS_PER_TREE; i < (t + 1) * APPLE_SLOTS_PER_TREE; i++) {
                if (!appleGone[i]) {
                    present++;
                }
            }
            if (present >= APPLE_MAX) {
                continue;
            }
            int i = pickFreeSlot(t * APPLE_SLOTS_PER_TREE, (t + 1) * APPLE_SLOTS_PER_TREE, appleGone, appleRegrow, now);
            if (i >= 0) {
                appleGone[i] = false;
                appleBorn[i] = now;
                for (int n = 0; n < 4; n++) {
                    spawn(P_SPARK, screenX(APPLE_X[i]), screenY(APPLE_Y[i]), (rnd.nextDouble() - 0.5) * 60,
                            (rnd.nextDouble() - 0.5) * 60, 0.7, 3 * uiScale, 0xFFE07A, 0);
                }
            }
        }
        for (int i = 0; i < FALL_MAX; i++) {
            if (fallState[i] == 1) {
                fallVy[i] += 2400 * dt;
                fallY[i] += fallVy[i] * dt;
                fallX[i] += fallVx[i] * dt;
                fallRot[i] += fallSpin[i] * dt;
                if (fallY[i] >= fallGround[i]) {
                    fallY[i] = fallGround[i];
                    fallBounces[i]++;
                    if (fallBounces[i] == 1) {
                        Sounds.play("apple_thud");
                    }
                    fallVy[i] = -fallVy[i] * 0.36;
                    fallVx[i] *= 0.5;
                    fallSpin[i] *= 0.5;
                    if (fallBounces[i] >= 3 || Math.abs(fallVy[i]) < 140) {
                        fallState[i] = 2;
                        fallRestStart[i] = now;
                    }
                }
            } else if (fallState[i] == 2) {
                if (now - fallRestStart[i] > APPLE_REST_MS + 1500) {
                    fallState[i] = 0;
                }
            }
        }
    }

    // ---------- Цветы ----------

    // Раскладывает цветы по лугу (один раз, всегда одинаково), обходя кусты и грибы.
    private void buildFlowers() {
        flowersBuilt = true;
        Random r = new Random(11);
        double[][] list = new double[FLOWER_COUNT][];
        int n = 0;
        int guard = 0;
        while (n < FLOWER_COUNT && guard++ < 5000) {
            double x = 25 + r.nextDouble() * (BG_W - 50);
            double y = MEADOW_TOP + r.nextDouble() * (MEADOW_BOTTOM - MEADOW_TOP);
            boolean ok = !(x > 520 && x < 1260 && r.nextDouble() < 0.7);     // середину обычно закрывает поле, там мест меньше
            for (double[] b : BUSHES) {
                double ex = (x - b[0]) / (b[2] * 1.15);
                double ey = (y - b[1]) / (b[3] * 1.2);
                if (ex * ex + ey * ey < 1) {
                    ok = false;
                }
            }
            for (int[] m : MUSHROOMS) {
                if (x > m[0] - 25 && x < m[2] + 25 && y > m[1] - 40 && y < m[3] + 25) {
                    ok = false;
                }
            }
            for (int i = 0; i < n && ok; i++) {
                if (Math.hypot(x - list[i][0], y - list[i][1]) < 30) {
                    ok = false;
                }
            }
            if (ok) {
                list[n++] = new double[]{x, y};
            }
        }
        java.util.Arrays.sort(list, 0, n, (a, b) -> Double.compare(a[1], b[1]));   // дальние рисуем первыми
        for (int i = 0; i < n; i++) {
            flX[i] = list[i][0];
            flY[i] = list[i][1];
            flColor[i] = FLOWER_COLORS[r.nextInt(FLOWER_COLORS.length)];
            switch (flColor[i]) {            // вид цветка по цвету: ромашка, космея, мак, василёк, лютик
                case 0xE8403C: flKind[i] = 2; break;
                case 0x6AA8F0: flKind[i] = 3; break;
                case 0xF4D03F: flKind[i] = 4; break;
                case 0xFFFFFF: flKind[i] = 0; break;
                default: flKind[i] = 1;
            }
        }
        for (int i = n; i < FLOWER_COUNT; i++) {
            flGone[i] = true;
            flRegrow[i] = Long.MAX_VALUE;
        }
    }

    // Размер цветка: чем ниже по картинке (ближе), тем крупнее (единицы фона).
    private static double flowerSize(double y) {
        return 4.5 + Math.max(0, y - 560) / 370.0 * 4.5;
    }

    // Центр цветка (головки) в координатах фона.
    private double flowerHeadY(int i) {
        return flY[i] - flowerSize(flY[i]) * 3.1;
    }

    // Срывает цветок i: он исчезает и вырастет снова.
    private void pickFlowerAt(int i) {
        Achievements.add("flowers", 1);
        Sounds.play("flower");
        flGone[i] = true;
        flRegrow[i] = System.currentTimeMillis() + SLOT_REST_MS;
        double sx0 = screenX(flX[i]);
        double sy0 = screenY(flowerHeadY(i));
        for (int n = 0; n < 8; n++) {
            spawn(P_SPARK, sx0, sy0, (rnd.nextDouble() - 0.5) * 140, -40 - rnd.nextDouble() * 80,
                    0.9 + rnd.nextDouble() * 0.4, 3.5 * uiScale, flColor[i], 260);
        }
    }

    // Возвращает выросшие цветы.
    private void updateFlowers() {
        long now = System.currentTimeMillis();
        if (now < nextFlowerAt) {
            return;
        }
        nextFlowerAt = now + 800 + (long) (rnd.nextDouble() * 4500);
        int present = 0;
        for (int i = 0; i < FLOWER_COUNT; i++) {
            if (!flGone[i]) {
                present++;
            }
        }
        if (present >= FLOWER_MAX) {
            return;
        }
        int i = pickFreeSlot(0, FLOWER_COUNT, flGone, flRegrow, now);
        if (i >= 0) {
            flGone[i] = false;
            flBorn[i] = now;
            for (int n = 0; n < 3; n++) {
                spawn(P_SPARK, screenX(flX[i]), screenY(flowerHeadY(i)), (rnd.nextDouble() - 0.5) * 50,
                        (rnd.nextDouble() - 0.5) * 50, 0.7, 2.5 * uiScale, 0xFFFFFF, 0);
            }
        }
    }

    // Цветок под точкой фона (bgX, bgY) или -1.
    private int flowerAt(double bgX, double bgY) {
        int best = -1;
        double bestDist = Double.MAX_VALUE;
        for (int i = 0; i < FLOWER_COUNT; i++) {
            if (flGone[i]) {
                continue;
            }
            double sz = flowerSize(flY[i]);
            double d = Math.hypot(bgX - flX[i], bgY - flowerHeadY(i));
            if (d < sz * 1.9 + 3 && d < bestDist) {
                bestDist = d;
                best = i;
            }
        }
        return best;
    }

    // Рисует цветок со стеблем и листиками (координаты фона).
    private void drawFlower(Graphics2D g0, int i, long now) {
        Graphics2D g = (Graphics2D) g0.create();
        double dim = dimF(0.74);
        double sz = flowerSize(flY[i]);
        double grow = flBorn[i] == 0 ? 1 : Math.min(1, (now - flBorn[i]) / 450.0);
        double x = flX[i];
        double y0 = flY[i];
        double h = sz * 3.1 * grow;
        double sway = Math.sin(time * 1.4 + x * 0.05) * sz * 0.18;
        double hx = x + sway;
        double hy = y0 - h;
        // тень на траве
        g.setColor(new Color(0, 0, 0, 38));
        g.fill(new Ellipse2D.Double(x - sz * 0.9, y0 - sz * 0.2, sz * 2, sz * 0.6));
        // стебель: тонкий, с изгибом и светлой полоской
        java.awt.geom.QuadCurve2D stem = new java.awt.geom.QuadCurve2D.Double(x, y0, x - sway * 0.2, y0 - h * 0.5, hx, hy);
        g.setColor(shade(0x2F7A34, dim));
        g.setStroke(new BasicStroke((float) (sz * 0.22), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(stem);
        g.setColor(shade(0x6DBB5A, dim));
        g.setStroke(new BasicStroke((float) (sz * 0.07), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(stem);
        // листья с прожилкой
        double[][] leaves = {{-1, 0.42, 1.25}, {1, 0.26, 1.1}};
        for (double[] lf : leaves) {
            double lx = x - sway * 0.1 * lf[1];
            double ly = y0 - h * lf[1];
            double dir = lf[0];
            double len = sz * lf[2] * grow;
            java.awt.geom.Path2D leaf = new java.awt.geom.Path2D.Double();
            leaf.moveTo(lx, ly);
            leaf.curveTo(lx + dir * len * 0.3, ly - len * 0.55, lx + dir * len * 0.95, ly - len * 0.5, lx + dir * len * 1.1, ly - len * 0.2);
            leaf.curveTo(lx + dir * len * 0.7, ly + len * 0.1, lx + dir * len * 0.3, ly + len * 0.08, lx, ly);
            leaf.closePath();
            g.setPaint(new GradientPaint((float) lx, (float) ly, shade(0x3E8A3C, dim), (float) (lx + dir * len), (float) (ly - len * 0.3), shade(0x7BC25A, dim)));
            g.fill(leaf);
            g.setColor(shade(0x2F6A2C, dim));
            g.setStroke(new BasicStroke((float) Math.max(0.3, sz * 0.05)));
            g.draw(new java.awt.geom.QuadCurve2D.Double(lx, ly, lx + dir * len * 0.5, ly - len * 0.25, lx + dir * len * 1.0, ly - len * 0.2));
        }
        // трава перед основанием стебля
        g.setStroke(new BasicStroke((float) Math.max(0.4, sz * 0.14), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        for (int k = -1; k <= 1; k++) {
            g.setColor(shade(k == 0 ? 0x3C8A3A : 0x5DAA48, dim));
            g.draw(new java.awt.geom.QuadCurve2D.Double(x + k * sz * 0.45, y0 + sz * 0.15, x + k * sz * 0.7, y0 - sz * 0.5, x + k * sz * 1.05, y0 - sz * (0.95 + 0.2 * k)));
        }
        // головка
        double r = Math.max(0.4, sz * grow);
        int kind = flKind[i];
        Color base = shade(flColor[i], dim);
        Color light = shade(blend(flColor[i], 0xFFFFFF, 0.5), dim);
        Color deep = shade(blend(flColor[i], 0x000000, 0.35), dim);
        AffineTransform keep = g.getTransform();
        g.translate(hx, hy);
        g.rotate(Math.sin(time * 0.9 + x) * 0.05 + (i % 7) * 0.9);
        g.setStroke(new BasicStroke((float) Math.max(0.25, r * 0.03)));
        if (kind == 0) {
            // ромашка: два ряда узких лепестков с бороздкой
            for (int row = 0; row < 2; row++) {
                int n = 14;
                for (int a2 = 0; a2 < n; a2++) {
                    AffineTransform t = g.getTransform();
                    g.rotate((a2 + row * 0.5) * 2 * Math.PI / n);
                    double pl = r * (row == 0 ? 1.35 : 1.15);
                    double pw = r * 0.3;
                    java.awt.geom.Path2D pet = new java.awt.geom.Path2D.Double();
                    pet.moveTo(r * 0.3, 0);
                    pet.curveTo(r * 0.6, -pw, pl * 0.97, -pw * 0.8, pl, 0);
                    pet.curveTo(pl * 0.97, pw * 0.8, r * 0.6, pw, r * 0.3, 0);
                    pet.closePath();
                    g.setPaint(new GradientPaint((float) (r * 0.3), 0f, row == 0 ? deep : base, (float) pl, 0f, light));
                    g.fill(pet);
                    g.setColor(new Color(0, 0, 0, 34));
                    g.draw(pet);
                    g.setColor(new Color(0, 0, 0, 22));
                    g.draw(new Line2D.Double(r * 0.45, 0, pl * 0.88, 0));
                    g.setTransform(t);
                }
            }
        } else if (kind == 1) {
            // космея: восемь широких лепестков с зубчиками на конце и прожилками
            for (int a2 = 0; a2 < 8; a2++) {
                AffineTransform t = g.getTransform();
                g.rotate(a2 * Math.PI / 4);
                double pl = r * 1.45;
                double pw = r * 0.62;
                java.awt.geom.Path2D pet = new java.awt.geom.Path2D.Double();
                pet.moveTo(r * 0.2, 0);
                pet.curveTo(r * 0.55, -pw * 1.0, pl * 0.88, -pw * 1.05, pl, -pw * 0.55);
                pet.lineTo(pl * 0.94, -pw * 0.2);
                pet.lineTo(pl * 1.0, 0);
                pet.lineTo(pl * 0.94, pw * 0.2);
                pet.lineTo(pl, pw * 0.55);
                pet.curveTo(pl * 0.88, pw * 1.05, r * 0.55, pw * 1.0, r * 0.2, 0);
                pet.closePath();
                g.setPaint(new GradientPaint((float) (r * 0.2), 0f, deep, (float) pl, 0f, light));
                g.fill(pet);
                g.setColor(new Color(0, 0, 0, 40));
                g.draw(pet);
                g.setColor(new Color(0, 0, 0, 28));
                for (int v = -1; v <= 1; v++) {
                    g.draw(new Line2D.Double(r * 0.25, 0, pl * 0.9, v * pw * 0.45));
                }
                g.setTransform(t);
            }
        } else if (kind == 2) {
            // мак: четыре широких смятых лепестка, тёмное пятно у основания, чёрные тычинки вокруг коробочки
            for (int a2 = 0; a2 < 4; a2++) {
                AffineTransform t = g.getTransform();
                g.rotate(a2 * Math.PI / 2 + 0.4);
                double pl = r * 1.5;
                double pw = r * 0.95;
                java.awt.geom.Path2D pet = new java.awt.geom.Path2D.Double();
                pet.moveTo(r * 0.1, 0);
                pet.curveTo(r * 0.3, -pw * 0.9, pl * 0.7, -pw * 1.25, pl * 0.98, -pw * 0.5);
                pet.curveTo(pl * 1.08, -pw * 0.1, pl * 1.02, pw * 0.4, pl * 0.9, pw * 0.7);
                pet.curveTo(pl * 0.6, pw * 1.2, r * 0.3, pw * 0.9, r * 0.1, 0);
                pet.closePath();
                g.setPaint(new RadialGradientPaint(new java.awt.geom.Point2D.Double(r * 0.2, 0), (float) (pl * 1.05),
                        new float[]{0f, 0.28f, 1f}, new Color[]{shade(0x2A0A12, dim), deep, light}));
                g.fill(pet);
                g.setColor(new Color(90, 0, 0, 50));
                for (int v = -2; v <= 2; v++) {      // складки на лепестке
                    g.draw(new java.awt.geom.QuadCurve2D.Double(r * 0.5, v * pw * 0.12, pl * 0.7, v * pw * 0.45, pl * 0.97, v * pw * 0.5));
                }
                g.setColor(new Color(60, 0, 0, 60));
                g.draw(pet);
                g.setTransform(t);
            }
        } else if (kind == 3) {
            // василёк: венчик из узких зубчатых лепестков-воронок вокруг тёмной серединки
            for (int row = 0; row < 2; row++) {
                int n = 10;
                for (int a2 = 0; a2 < n; a2++) {
                    AffineTransform t = g.getTransform();
                    g.rotate((a2 + row * 0.5) * 2 * Math.PI / n);
                    double pl = r * (row == 0 ? 1.5 : 1.2);
                    double pw = r * 0.22;
                    java.awt.geom.Path2D pet = new java.awt.geom.Path2D.Double();
                    pet.moveTo(r * 0.2, -pw * 0.4);
                    pet.lineTo(pl * 0.8, -pw * 1.1);
                    pet.lineTo(pl, -pw * 0.7);
                    pet.lineTo(pl * 0.92, -pw * 0.2);
                    pet.lineTo(pl * 1.05, 0);
                    pet.lineTo(pl * 0.92, pw * 0.2);
                    pet.lineTo(pl, pw * 0.7);
                    pet.lineTo(pl * 0.8, pw * 1.1);
                    pet.lineTo(r * 0.2, pw * 0.4);
                    pet.closePath();
                    g.setPaint(new GradientPaint((float) (r * 0.2), 0f, deep, (float) pl, 0f, row == 0 ? base : light));
                    g.fill(pet);
                    g.setColor(new Color(0, 0, 40, 40));
                    g.draw(pet);
                    g.setTransform(t);
                }
            }
        } else {
            // лютик: пять глянцевых округлых лепестков, блестящая середина
            for (int a2 = 0; a2 < 5; a2++) {
                AffineTransform t = g.getTransform();
                g.rotate(a2 * 2 * Math.PI / 5);
                double pl = r * 1.4;
                java.awt.geom.Path2D pet = new java.awt.geom.Path2D.Double();
                pet.moveTo(r * 0.1, 0);
                pet.curveTo(r * 0.4, -r * 1.0, pl * 1.0, -r * 0.9, pl, 0);
                pet.curveTo(pl * 1.0, r * 0.9, r * 0.4, r * 1.0, r * 0.1, 0);
                pet.closePath();
                g.setPaint(new RadialGradientPaint(new java.awt.geom.Point2D.Double(pl * 0.55, -r * 0.15), (float) (pl * 0.8),
                        new float[]{0f, 0.5f, 1f}, new Color[]{light, base, deep}));
                g.fill(pet);
                g.setColor(new Color(255, 255, 255, 120));
                g.fill(new Ellipse2D.Double(pl * 0.45, -r * 0.55, pl * 0.35, r * 0.25));
                g.setColor(new Color(0, 0, 0, 36));
                g.draw(pet);
                g.setTransform(t);
            }
        }
        g.setTransform(keep);
        // серединка по виду цветка
        if (kind == 2) {
            double cr = r * 0.3;
            g.setColor(new Color(20, 10, 20, 230));
            for (int d = 0; d < 18; d++) {           // тычинки
                double ang = d * 2 * Math.PI / 18;
                g.fill(new Ellipse2D.Double(hx + Math.cos(ang) * cr * 1.6 - r * 0.05, hy + Math.sin(ang) * cr * 1.6 - r * 0.05, r * 0.1, r * 0.1));
            }
            g.setPaint(new RadialGradientPaint((float) (hx - cr * 0.3), (float) (hy - cr * 0.3), (float) (cr * 1.3),
                    new float[]{0f, 1f}, new Color[]{shade(0x9CB070, dim), shade(0x4A5A30, dim)}));
            g.fill(new Ellipse2D.Double(hx - cr, hy - cr, cr * 2, cr * 2));
        } else if (kind == 3) {
            double cr = r * 0.3;
            g.setColor(shade(0x2A2A6A, dim));
            for (int d = 0; d < 9; d++) {
                double ang = d * 2.3;
                g.fill(new Ellipse2D.Double(hx + Math.cos(ang) * cr * 0.8 - r * 0.07, hy + Math.sin(ang) * cr * 0.8 - r * 0.07, r * 0.14, r * 0.14));
            }
        } else {
            int core = kind == 0 ? 0xF2B01E : kind == 4 ? 0xE0A800 : 0xFFD94A;
            double cr = r * (kind == 0 ? 0.5 : kind == 4 ? 0.3 : 0.28);
            g.setPaint(new RadialGradientPaint((float) (hx - cr * 0.3), (float) (hy - cr * 0.3), (float) (cr * 1.4),
                    new float[]{0f, 0.6f, 1f}, new Color[]{shade(blend(core, 0xFFFFFF, 0.45), dim), shade(core, dim), shade(blend(core, 0x000000, 0.4), dim)}));
            g.fill(new Ellipse2D.Double(hx - cr, hy - cr, cr * 2, cr * 2));
            g.setColor(new Color(110, 60, 0, 90));
            for (int d = 0; d < 8; d++) {
                double ang = d * 2.4;
                double dd = cr * (0.2 + 0.6 * ((d * 37) % 10) / 10.0);
                g.fill(new Ellipse2D.Double(hx + Math.cos(ang) * dd - cr * 0.06, hy + Math.sin(ang) * dd - cr * 0.06, cr * 0.12, cr * 0.12));
            }
        }
        g.dispose();
    }

    private static int blend(int a, int b, double t) {
        int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int gr = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return (r << 16) | (gr << 8) | bl;
    }

    // Рисует гриб в рамке box (координаты фона): шляпка с объёмом и бликом, пластинки под ней, ножка с утолщением,
    // пятнышки разной формы, рядом маленький грибок и трава у основания.
    private void drawMushroom(Graphics2D g0, int[] box) {
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
        double dim = dimF(0.74);
        double bw = box[2] - box[0];
        double bh = box[3] - box[1];
        double cx = box[0] + bw / 2;
        // мягкая тень на траве
        g.setPaint(new RadialGradientPaint((float) (cx + bw * 0.1), (float) (box[3] - bh * 0.02), (float) (bw * 0.75),
                new float[]{0f, 1f}, new Color[]{new Color(0, 0, 0, 80), new Color(0, 0, 0, 0)}));
        g.fill(new Ellipse2D.Double(cx - bw * 0.7, box[3] - bh * 0.14, bw * 1.5, bh * 0.28));
        // маленький грибок слева
        drawMushroomBody(g, cx - bw * 0.62, box[3] + 1, bw * 0.4, bh * 0.5, dim, 0.4);
        drawMushroomBody(g, cx, box[3], bw, bh, dim, 1.0);
        // трава у основания
        g.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        for (int i = 0; i < 9; i++) {
            double gx = cx - bw * 0.7 + i * bw * 0.17;
            double lean = (i % 3 - 1) * 4;
            double blade = bh * (0.12 + 0.1 * ((i * 7) % 4) / 3.0);
            g.setColor(shade(i % 2 == 0 ? 0x4E9A38 : 0x6DB84A, dim));
            g.draw(new java.awt.geom.Line2D.Double(gx, box[3] + 2, gx + lean, box[3] + 2 - blade));
        }
        g.dispose();
    }

    // Один гриб с основанием в точке (cx, base), шириной шляпки bw и общей высотой bh.
    private void drawMushroomBody(Graphics2D g, double cx, double base, double bw, double bh, double dim, double k) {
        double top = base - bh;
        double capH = bh * 0.62;
        double stemTop = top + capH * 0.7;
        // ножка: сужается кверху, внизу утолщение
        java.awt.geom.Path2D stem = new java.awt.geom.Path2D.Double();
        stem.moveTo(cx - bw * 0.15, stemTop);
        stem.curveTo(cx - bw * 0.12, base - bh * 0.3, cx - bw * 0.2, base - bh * 0.12, cx - bw * 0.22, base);
        stem.lineTo(cx + bw * 0.22, base);
        stem.curveTo(cx + bw * 0.2, base - bh * 0.12, cx + bw * 0.14, base - bh * 0.3, cx + bw * 0.15, stemTop);
        stem.closePath();
        g.setPaint(new GradientPaint((float) (cx - bw * 0.22), 0, shade(0xF7EDD8, dim), (float) (cx + bw * 0.22), 0, shade(0xB8A47C, dim)));
        g.fill(stem);
        g.setColor(new Color(0, 0, 0, 38));
        g.fill(new Ellipse2D.Double(cx - bw * 0.16, stemTop - 1, bw * 0.32, bh * 0.09));   // тень от шляпки
        // кольцо на ножке
        g.setColor(shade(0xEFE3C6, dim));
        g.fill(new Ellipse2D.Double(cx - bw * 0.17, stemTop + bh * 0.1, bw * 0.34, bh * 0.07));
        // пластинки под шляпкой
        double gillY = top + capH * 0.86;
        g.setColor(shade(0xE6D2A6, dim));
        g.fill(new Ellipse2D.Double(cx - bw * 0.46, gillY - bh * 0.045, bw * 0.92, bh * 0.14));
        g.setColor(new Color(120, 90, 50, 70));
        g.setStroke(new BasicStroke(0.8f));
        for (int i = -4; i <= 4; i++) {
            g.draw(new java.awt.geom.Line2D.Double(cx + i * bw * 0.1, gillY - bh * 0.02, cx + i * bw * 0.075, gillY + bh * 0.07));
        }
        // шляпка: купол с градиентом (свет слева сверху, тень по краю)
        java.awt.geom.Path2D cap = new java.awt.geom.Path2D.Double();
        cap.moveTo(cx - bw * 0.5, gillY);
        cap.curveTo(cx - bw * 0.52, top + capH * 0.2, cx - bw * 0.2, top - bh * 0.02, cx, top);
        cap.curveTo(cx + bw * 0.22, top - bh * 0.02, cx + bw * 0.52, top + capH * 0.22, cx + bw * 0.5, gillY);
        cap.curveTo(cx + bw * 0.25, gillY + bh * 0.06, cx - bw * 0.25, gillY + bh * 0.06, cx - bw * 0.5, gillY);
        cap.closePath();
        g.setPaint(new RadialGradientPaint((float) (cx - bw * 0.16), (float) (top + capH * 0.28), (float) (bw * 0.78),
                new float[]{0f, 0.45f, 1f},
                new Color[]{shade(0xFF7A62, dim), shade(0xD7392B, dim), shade(0x7F1912, dim)}));
        g.fill(cap);
        // пятнышки разной формы с тенью
        double[][] spots = {{-0.25, 0.32, 0.17, 0.12}, {0.08, 0.16, 0.2, 0.14}, {0.3, 0.42, 0.12, 0.09},
                {-0.05, 0.5, 0.11, 0.07}, {0.22, 0.25, 0.08, 0.07}, {-0.34, 0.5, 0.08, 0.06}};
        java.awt.Shape oldClip = g.getClip();
        g.clip(cap);
        for (double[] sp : spots) {
            double sx = cx + sp[0] * bw;
            double sy = top + sp[1] * capH;
            double sw = sp[2] * bw * k;
            double sh = sp[3] * capH * k;
            if (k < 1) {
                sw = sp[2] * bw;
                sh = sp[3] * capH;
            }
            g.setColor(new Color(90, 20, 15, 70));
            g.fill(new Ellipse2D.Double(sx - sw / 2 + 1, sy - sh / 2 + 1.2, sw, sh));
            g.setColor(shade(0xFFFBEF, dim));
            g.fill(new Ellipse2D.Double(sx - sw / 2, sy - sh / 2, sw, sh));
        }
        // блик
        g.setPaint(new GradientPaint((float) (cx - bw * 0.3), (float) (top + capH * 0.1), new Color(255, 255, 255, 120),
                (float) (cx - bw * 0.1), (float) (top + capH * 0.4), new Color(255, 255, 255, 0)));
        g.fill(new Ellipse2D.Double(cx - bw * 0.38, top + capH * 0.08, bw * 0.34, capH * 0.3));
        // тёмная кромка снизу
        g.setPaint(new GradientPaint(0, (float) (gillY - capH * 0.3), new Color(60, 0, 0, 0), 0, (float) (gillY + bh * 0.05), new Color(60, 0, 0, 90)));
        g.fill(new java.awt.geom.Rectangle2D.Double(cx - bw * 0.55, gillY - capH * 0.3, bw * 1.1, capH * 0.4));
        g.setClip(oldClip);
    }

    // ---------- Щелчки ----------

    // Есть ли в этой точке что-то интерактивное (для курсора «рука»).
    public boolean hit(int x, int y) {
        return probe(x, y, false);
    }

    // Щелчок по панели. Возвращает true, если щелчок что-то сделал (тогда игре его передавать не надо).
    public boolean click(int x, int y) {
        return probe(x, y, true);
    }

    // Общий разбор точки. Идём от верхних предметов к нижним.
    private boolean probe(int x, int y, boolean act) {
        setViewport();
        if (orig == null || w <= 0 || !Settings.isEffects()) {
            return false;
        }
        double bgX = (x - ox) / s;
        double bgY = (y - oy) / s;

        if (act) {
            Runners.Poke rp = runners.poke(bgX, bgY);
            if (rp != null) {
                pokeRunner(rp);
                return true;
            }
        } else if (runners.hit(bgX, bgY)) {
            return true;
        }

        if (baseTheme == Settings.THEME_CYCLE && theme == Settings.THEME_DAY) {
            double[] sun = sunPos();
            if (sun[3] > 0.15 && Math.hypot(x - sun[0], y - sun[1]) < sun[2] * 1.2 && skyArea().contains(x, y)) {
                if (act) {
                    pokeSun(sun);
                }
                return true;
            }
        }
        if (theme == Settings.THEME_EVENING) {
            double[] moon = moonPos();
            if (Math.hypot(x - moon[0], y - moon[1]) < moon[2] * 1.15) {
                if (act) {
                    shakeMoon(moon);
                }
                return true;
            }
            int star = starAt(x, y);
            if (star >= 0) {
                if (act) {
                    touchStar(star);
                }
                return true;
            }
        }

        if (theme == Settings.THEME_DAY) {
            for (int i = 0; i < BUTTERFLIES; i++) {
                if (Math.hypot(x - bx[i], y - by[i]) < 24 * uiScale) {
                    if (act) {
                        Achievements.add("butterflies", 1);
                        Sounds.play("flutter");
                        bFlee[i] = 2.2;
                        for (int n = 0; n < 8; n++) {
                            spawn(P_SPARK, bx[i], by[i], (rnd.nextDouble() - 0.5) * 160, (rnd.nextDouble() - 0.5) * 160,
                                    0.8, 3.5 * uiScale, BUTTERFLY_COLORS[n % BUTTERFLY_COLORS.length], 0);
                        }
                    }
                    return true;
                }
            }
        } else if (theme == Settings.THEME_EVENING) {
            for (int i = 0; i < FIREFLIES; i++) {
                if (Math.hypot(x - fx[i], y - fy[i]) < 22 * uiScale) {
                    if (act) {
                        Achievements.add("fireflies", 1);
                        Sounds.play("chime");
                        fFlash[i] = 1.0;
                        for (int n = 0; n < 10; n++) {
                            spawn(P_SPARK, fx[i], fy[i], (rnd.nextDouble() - 0.5) * 140, (rnd.nextDouble() - 0.5) * 140,
                                    0.9, 3 * uiScale, 0xEFFF8A, 0);
                        }
                    }
                    return true;
                }
            }
        }

        if (theme != Settings.THEME_WINTER) {
            // Лежащие яблоки: подобрать.
            for (int i = 0; i < FALL_MAX; i++) {
                if (fallState[i] == 2 && Math.hypot(bgX - fallX[i], bgY - fallY[i]) < APPLE_R * 1.8) {
                    if (act) {
                        fallState[i] = 0;
                        for (int n = 0; n < 8; n++) {
                            spawn(P_SPARK, screenX(fallX[i]), screenY(fallY[i]), (rnd.nextDouble() - 0.5) * 180,
                                    -30 - rnd.nextDouble() * 120, 0.8, 3.5 * uiScale, 0xFF6A5A, 300);
                        }
                    }
                    return true;
                }
            }
            // Яблоки на дереве: срываем ближайшее.
            int nearest = -1;
            double nearestDist = 13;
            for (int i = 0; i < APPLE_X.length; i++) {
                double d = Math.hypot(bgX - APPLE_X[i], bgY - APPLE_Y[i]);
                if (!appleGone[i] && d < nearestDist) {
                    nearestDist = d;
                    nearest = i;
                }
            }
            if (nearest >= 0) {
                if (act) {
                    pickApple(nearest);
                }
                return true;
            }
            // Грибы: выпускают споры.
            for (int[] box : MUSHROOMS) {
                if (bgX >= box[0] && bgX <= box[2] && bgY >= box[1] && bgY <= box[3]) {
                    if (act) {
                        Achievements.add("spores", 1);
                        Sounds.play("spore");
                        double capX = (box[0] + box[2]) / 2.0;
                        // объёмное облако: сначала крупные мягкие клубы, поверх них россыпь спор
                        for (int n = 0; n < 9; n++) {
                            double a = rnd.nextDouble() * Math.PI * 2;
                            spawn(P_PUFF, screenX(capX + Math.cos(a) * 14), screenY(box[1] + 4 + Math.sin(a) * 6),
                                    Math.cos(a) * (14 + rnd.nextDouble() * 22), -12 - rnd.nextDouble() * 26,
                                    2.2 + rnd.nextDouble() * 1.4, (9 + rnd.nextDouble() * 9) * uiScale, 0xF1E6C2, 0);
                        }
                        for (int n = 0; n < 48; n++) {
                            double a = rnd.nextDouble() * Math.PI * 2;
                            double sp = 14 + rnd.nextDouble() * 70;
                            spawn(P_SPORE, screenX(capX + (rnd.nextDouble() - 0.5) * (box[2] - box[0])), screenY(box[1] + 6),
                                    Math.cos(a) * sp, -18 - rnd.nextDouble() * 55, 1.8 + rnd.nextDouble() * 1.8,
                                    (1.4 + rnd.nextDouble() * 2.4) * uiScale, rnd.nextBoolean() ? 0xF4E9C8 : 0xE8D9A8, 0);
                        }
                    }
                    return true;
                }
            }
            // Цветы.
            int flower = flowerAt(bgX, bgY);
            if (flower >= 0) {
                if (act) {
                    pickFlowerAt(flower);
                }
                return true;
            }
        }

        if (theme == Settings.THEME_WINTER) {
            int sm = snowmanAt(bgX, bgY);
            if (sm >= 0) {
                if (act) {
                    touchSnowman(sm);
                }
                return true;
            }
        }

        // Кроны больших деревьев: ударить по дереву.
        for (int c = 0; c < CROWNS.length; c++) {
            double ex = (bgX - CROWNS[c][0]) / CROWNS[c][2];
            double ey = (bgY - CROWNS[c][1]) / CROWNS[c][3];
            if (ex * ex + ey * ey <= 1) {
                if (act) {
                    shakeTree(c);
                }
                return true;
            }
        }

        // Зимой по сугробам лепим снеговика: каждый щелчок добавляет следующую часть.
        if (theme == Settings.THEME_WINTER && bgY >= SNOW_TOP && bgY <= SNOW_BOTTOM && !inBush(bgX, bgY)) {
            if (act) {
                buildSnowman(bgX, bgY);
            }
            return true;
        }

        if (theme == Settings.THEME_RAIN) {
            rain.setView(w, h, ox, oy, s, uiScale);
            if (rain.probe(x, y, act)) {
                return true;
            }
        }
        // Зимой щелчок по любому месту выпускает облачко снежинок (но поле от этого не «занято»).
        if (act && theme == Settings.THEME_WINTER) {
            for (int n = 0; n < 26; n++) {
                double angle = rnd.nextDouble() * 6.283;
                double speed = 30 + rnd.nextDouble() * 150;
                spawn(P_SNOW, x, y, Math.cos(angle) * speed, Math.sin(angle) * speed - 40, 1.3 + rnd.nextDouble() * 0.8,
                        (1.5 + rnd.nextDouble() * 2.5) * uiScale, 0xFFFFFF, 60);
            }
        }
        return false;
    }

    // Встряхивает крону: с неё сыплются листья (зимой снег), с этого дерева может упасть яблоко.
    private void shakeTree(int crown) {
        double cx = CROWNS[crown][0];
        double cy = CROWNS[crown][1];
        double rx = CROWNS[crown][2];
        double ry = CROWNS[crown][3];
        int count = theme == Settings.THEME_WINTER ? 26 : 16;
        for (int n = 0; n < count; n++) {
            double angle = rnd.nextDouble() * 6.283;
            double dist = Math.sqrt(rnd.nextDouble());
            double bgPx = cx + Math.cos(angle) * rx * dist;
            double bgPy = cy + Math.sin(angle) * ry * dist * 0.8;
            double sxp = screenX(bgPx);
            double syp = screenY(bgPy);
            if (theme == Settings.THEME_WINTER) {
                spawn(P_SNOW, sxp, syp, (rnd.nextDouble() - 0.5) * 50, rnd.nextDouble() * 30,
                        1.4 + rnd.nextDouble() * 1.0, (2.5 + rnd.nextDouble() * 3.5) * uiScale, 0xFFFFFF, 300);
            } else {
                spawn(P_LEAF, sxp, syp, (rnd.nextDouble() - 0.5) * 80, rnd.nextDouble() * 20,
                        3 + rnd.nextDouble() * 3, (4 + rnd.nextDouble() * 3) * uiScale,
                        LEAF_COLORS[rnd.nextInt(LEAF_COLORS.length)], 70);
            }
        }
        // Яблоко падает только с того дерева, которое трясут.
        if (theme != Settings.THEME_WINTER && rnd.nextDouble() < 0.4) {
            int pick = -1;
            int seen = 0;
            for (int i = 0; i < APPLE_X.length; i++) {
                if (!appleGone[i] && APPLE_TREE[i] == crown) {
                    seen++;
                    if (rnd.nextInt(seen) == 0) {
                        pick = i;
                    }
                }
            }
            if (pick >= 0) {
                pickApple(pick);
            }
        }
    }

    // ---------- Частицы ----------

    // Создаёт частицу. Если все ячейки заняты, пропускаем (лишняя искра не важна).
    private void spawn(int type, double x, double y, double vx, double vy, double life, double size, int color,
                       double gravity) {
        for (int i = 0; i < PART_MAX; i++) {
            if (plife[i] <= 0) {
                px[i] = x;
                py[i] = y;
                pvx[i] = vx;
                pvy[i] = vy;
                plife[i] = life;
                pmax[i] = life;
                psize[i] = size;
                ptype[i] = type;
                pcolor[i] = color;
                pgrav[i] = gravity;
                prot[i] = rnd.nextDouble() * 6.28;
                pspin[i] = (rnd.nextDouble() - 0.5) * 6;
                return;
            }
        }
    }

    private void updateParticles(double dt) {
        for (int i = 0; i < PART_MAX; i++) {
            if (plife[i] <= 0) {
                continue;
            }
            plife[i] -= dt;
            prot[i] += pspin[i] * dt;
            if (ptype[i] == P_LEAF) {
                // Листок: падает до скорости около 60 пикселей в секунду и качается из стороны в сторону.
                pvy[i] += (pgrav[i] - pvy[i] * 1.2) * dt;
                pvx[i] += (Math.sin(time * 2.6 + prot[i] * 3) * 55 - pvx[i]) * Math.min(1, dt * 2.5);
            } else if (ptype[i] == P_SPORE || ptype[i] == P_PUFF) {
                pvx[i] += Math.sin(time * 2 + prot[i] * 4) * 12 * dt;
                pvx[i] *= Math.exp(-1.2 * dt);
                pvy[i] += (-14 - pvy[i]) * Math.min(1, dt * 1.2);
            } else {
                pvy[i] += pgrav[i] * dt;
                double drag = Math.exp(-1.6 * dt);
                pvx[i] *= drag;
                if (ptype[i] != P_SNOW) {
                    pvy[i] *= drag;
                }
            }
            px[i] += pvx[i] * dt;
            py[i] += pvy[i] * dt;
        }
    }

    // Изредка роняем листик (или комочек снега) с кроны.
    private void updateAmbient(double dt) {
        ambientTimer -= dt;
        if (ambientTimer > 0) {
            return;
        }
        ambientTimer = 2.5 + rnd.nextDouble() * 3.5;
        int c = rnd.nextInt(CROWNS.length);
        double angle = rnd.nextDouble() * 6.283;
        double dist = Math.sqrt(rnd.nextDouble());
        double sxp = screenX(CROWNS[c][0] + Math.cos(angle) * CROWNS[c][2] * dist);
        double syp = screenY(CROWNS[c][1] + Math.abs(Math.sin(angle)) * CROWNS[c][3] * dist * 0.8);
        if (sxp < 0 || sxp > w || syp < 0 || syp > h) {
            return;
        }
        if (theme == Settings.THEME_WINTER) {
            spawn(P_SNOW, sxp, syp, (rnd.nextDouble() - 0.5) * 20, 10, 2.2, (2 + rnd.nextDouble() * 2) * uiScale,
                    0xFFFFFF, 220);
        } else {
            spawn(P_LEAF, sxp, syp, 0, 0, 7 + rnd.nextDouble() * 3, 5 * uiScale,
                    LEAF_COLORS[rnd.nextInt(LEAF_COLORS.length)], 70);
        }
    }

    // ---------- Снег ----------

    private void updateSnow(double dt) {
        double wind = 12 * Math.sin(time * 0.35) * uiScale;
        double radius = 140 * uiScale;
        for (int i = 0; i < SNOW_COUNT; i++) {
            double depth = sDepth[i];
            double fall = (18 + depth * 55) * uiScale;
            sPhase[i] += dt * (0.6 + depth);
            // Ветер от курсора: снежинки отлетают от него и подхватываются движением мыши.
            if (hasMouse) {
                double dx = sx[i] - mx;
                double dy = sy[i] - my;
                double dist = Math.sqrt(dx * dx + dy * dy);
                if (dist < radius && dist > 0.001) {
                    double power = 1 - dist / radius;
                    sPushX[i] += ((dx / dist) * 420 + mvx * 0.9) * power * dt * (0.6 + depth * 0.8);
                    sPushY[i] += ((dy / dist) * 420 + mvy * 0.9) * power * dt * (0.6 + depth * 0.8);
                }
            }
            double decay = Math.exp(-1.5 * dt);
            sPushX[i] *= decay;
            sPushY[i] *= decay;
            sx[i] += (Math.sin(sPhase[i]) * 14 * uiScale + wind * (0.4 + depth) + sPushX[i]) * dt;
            sy[i] += (fall + sPushY[i]) * dt;
            if (sy[i] > h + 12) {
                sy[i] = -12;
                sx[i] = rnd.nextDouble() * w;
                sPushX[i] = 0;
                sPushY[i] = 0;
            } else if (sy[i] < -60) {
                sy[i] = h + 10;
            }
            if (sx[i] < -30) {
                sx[i] = w + 30;
            } else if (sx[i] > w + 30) {
                sx[i] = -30;
            }
        }
    }

    // ---------- Бабочки ----------

    private void newButterflyTarget(int i) {
        btx[i] = 40 + rnd.nextDouble() * Math.max(1, w - 80);
        bty[i] = 40 + rnd.nextDouble() * Math.max(1, h - 80);
        bNext[i] = time + 3 + rnd.nextDouble() * 4;
    }

    private void updateButterflies(double dt) {
        for (int i = 0; i < BUTTERFLIES; i++) {
            double dx = btx[i] - bx[i];
            double dy = bty[i] - by[i];
            double dist = Math.sqrt(dx * dx + dy * dy);
            if (dist < 30 * uiScale || time > bNext[i]) {
                newButterflyTarget(i);
                dx = btx[i] - bx[i];
                dy = bty[i] - by[i];
                dist = Math.sqrt(dx * dx + dy * dy);
            }
            double speed = (60 + i * 9) * uiScale;
            double dirX = dx / Math.max(1, dist);
            double dirY = dy / Math.max(1, dist);
            // Порхающий путь: добавка поперёк направления.
            double wobble = Math.sin(time * 3 + bPhase[i] * 2) * 45 * uiScale;
            double wantX = dirX * speed - dirY * wobble;
            double wantY = dirY * speed + dirX * wobble;
            // От курсора убегают.
            if (hasMouse) {
                double mdx = bx[i] - mx;
                double mdy = by[i] - my;
                double md = Math.sqrt(mdx * mdx + mdy * mdy);
                double scare = 130 * uiScale;
                if (md < scare && md > 0.001) {
                    double power = 1 - md / scare;
                    wantX += mdx / md * 260 * uiScale * power;
                    wantY += mdy / md * 260 * uiScale * power;
                }
            }
            if (bFlee[i] > 0) {
                bFlee[i] -= dt;
                wantX *= 2.4;
                wantY *= 2.4;
            }
            double blend = Math.min(1, dt * 4);
            bvx[i] += (wantX - bvx[i]) * blend;
            bvy[i] += (wantY - bvy[i]) * blend;
            bx[i] += bvx[i] * dt;
            by[i] += bvy[i] * dt;
            bx[i] = Math.max(-20, Math.min(w + 20, bx[i]));
            by[i] = Math.max(-20, Math.min(h + 20, by[i]));
            double flapSpeed = 15 + Math.hypot(bvx[i], bvy[i]) * 0.05;
            bPhase[i] += dt * flapSpeed;
        }
    }

    // ---------- Светлячки ----------

    private void updateFireflies(double dt) {
        for (int i = 0; i < FIREFLIES; i++) {
            fvx[i] += (rnd.nextDouble() - 0.5) * 220 * dt;
            fvy[i] += (rnd.nextDouble() - 0.5) * 220 * dt;
            // Слегка тянутся к «фонарику».
            if (hasMouse) {
                double dx = mx - fx[i];
                double dy = my - fy[i];
                double dist = Math.sqrt(dx * dx + dy * dy);
                if (dist < 320 * uiScale && dist > 40) {
                    fvx[i] += dx / dist * 22 * dt;
                    fvy[i] += dy / dist * 22 * dt;
                }
            }
            double limit = 48 * uiScale;
            double speed = Math.hypot(fvx[i], fvy[i]);
            if (speed > limit) {
                fvx[i] *= limit / speed;
                fvy[i] *= limit / speed;
            }
            fx[i] += fvx[i] * dt;
            fy[i] += fvy[i] * dt;
            if (fx[i] < 0 || fx[i] > w) {
                fvx[i] = -fvx[i];
                fx[i] = Math.max(0, Math.min(w, fx[i]));
            }
            if (fy[i] < 0 || fy[i] > h) {
                fvy[i] = -fvy[i];
                fy[i] = Math.max(0, Math.min(h, fy[i]));
            }
            fPhase[i] += dt * (1.1 + (i % 4) * 0.35);
            if (fFlash[i] > 0) {
                fFlash[i] -= dt;
            }
        }
    }

    // ---------- Снеговик ----------

    // Попадает ли точка фона в куст (там снег не лепим).
    private static boolean inBush(double x, double y) {
        for (double[] b : BUSHES) {
            double ex = (x - b[0]) / (b[2] * 1.05);
            double ey = (y - b[1]) / (b[3] * 1.1);
            if (ex * ex + ey * ey < 1) {
                return true;
            }
        }
        return false;
    }

    // Размер снеговика: чем ниже по картинке (ближе), тем крупнее.
    private static double snowmanUnit(double y) {
        return (0.75 + Math.max(0, y - SNOW_TOP) / 360.0 * 0.7) * 30;
    }

    // Высота верхней точки снеговика над основанием (единицы фона) для текущей стадии.
    private static double snowmanHeight(int stage, double u) {
        double r1 = u;
        double r2 = 0.74 * u;
        double r3 = 0.56 * u;
        double h1 = r1 * 2;
        double h2 = h1 - r1 * 0.2 + r2 * 2 * 0.78;
        double h3 = h2 + r3 * 2 * 0.9;
        double[] hs = {0, h1, h2, h3, h3 + r3 * 1.7, h3 + r3 * 1.7};
        return hs[Math.max(1, Math.min(5, stage))];
    }

    // Номер снеговика под точкой фона или -1.
    private int snowmanAt(double bgX, double bgY) {
        for (int i = 0; i < SM_MAX; i++) {
            if (smStage[i] <= 0) {
                continue;
            }
            double u = snowmanUnit(smY[i]);
            double top = smY[i] - snowmanHeight(smStage[i], u);
            if (Math.abs(bgX - smX[i]) < u * 1.15 && bgY > top - 4 && bgY < smY[i] + 8) {
                return i;
            }
        }
        return -1;
    }

    // Щелчок по снеговику: достраиваем, а готовому кивает и «здоровается».
    private void touchSnowman(int i) {
        if (smStage[i] < SM_STAGES) {
            advanceSnowman(i);
        } else {
            smWiggleAt[i] = System.currentTimeMillis();
            Achievements.add("snowman_hi", 1);
            Sounds.play("hello");
            snowPuff(smX[i], smY[i] - snowmanHeight(5, snowmanUnit(smY[i])) * 0.6, 8);
        }
    }

    // Щелчок по сугробу: достраиваем незаконченного снеговика или начинаем нового.
    private void buildSnowman(double bgX, double bgY) {
        for (int i = 0; i < SM_MAX; i++) {
            if (smStage[i] > 0 && smStage[i] < SM_STAGES) {
                advanceSnowman(i);
                return;
            }
        }
        int slot = 0;
        for (int i = 0; i < SM_MAX; i++) {
            if (smStage[i] == 0) {
                slot = i;
                break;
            }
            if (smBorn[i] < smBorn[slot]) {
                slot = i;      // все заняты: заменяем самого старого
            }
        }
        smX[slot] = bgX;
        smY[slot] = bgY;
        smStage[slot] = 0;
        smBorn[slot] = System.currentTimeMillis();
        advanceSnowman(slot);
    }

    private void advanceSnowman(int i) {
        smStage[i]++;
        Sounds.play("pop" + Math.min(5, smStage[i]));
        smStageAt[i] = System.currentTimeMillis();
        double u = snowmanUnit(smY[i]);
        snowPuff(smX[i], smY[i] - snowmanHeight(smStage[i], u) * 0.6, 14);
        if (smStage[i] == SM_STAGES) {
            Achievements.add("snowman", 1);
            Sounds.play("snowman_done");
            Achievements.add("snowmen5", 1);
            snowPuff(smX[i], smY[i] - snowmanHeight(5, u) * 0.5, 26);
        }
    }

    // Облачко снежинок в точке фона.
    // Щелчок по бегущему зверьку: крик, летят перья (или шерсть), считаем достижения.
    private void pokeRunner(Runners.Poke p) {
        Sounds.play(p.fox ? "yip" : "honk");
        for (int n = 0; n < 9; n++) {
            double angle = rnd.nextDouble() * 6.283;
            double speed = 30 + rnd.nextDouble() * 120;
            spawn(P_LEAF, screenX(p.x), screenY(p.y - 20), Math.cos(angle) * speed, Math.sin(angle) * speed - 70,
                    1.2 + rnd.nextDouble() * 0.9, (2.5 + rnd.nextDouble() * 2.5) * uiScale,
                    p.fox ? 0xE07A2C : 0xFFFFFF, 90);
        }
        if (p.fox) {
            Achievements.add("yip", 1);
        } else {
            Achievements.add("honk", 1);
            if (p.flock && p.count >= 4) {
                Achievements.add("flock_poke", 1);
            }
        }
    }

    private void snowPuff(double bgX, double bgY, int count) {
        for (int n = 0; n < count; n++) {
            double angle = rnd.nextDouble() * 6.283;
            double speed = 20 + rnd.nextDouble() * 110;
            spawn(P_SNOW, screenX(bgX), screenY(bgY), Math.cos(angle) * speed, Math.sin(angle) * speed - 30,
                    0.9 + rnd.nextDouble() * 0.8, (1.5 + rnd.nextDouble() * 2.5) * uiScale, 0xFFFFFF, 120);
        }
    }

    private static double easeOutBack(double p) {
        double c = p - 1;
        return 1 + 2.70158 * c * c * c + 1.70158 * c * c;
    }

    // Снежный шар с объёмом: свет сверху справа (координаты фона).
    private static void snowBall(Graphics2D g, double cx, double cy, double r) {
        g.setPaint(new RadialGradientPaint((float) (cx + r * 0.32), (float) (cy - r * 0.38), (float) (r * 1.45),
                new float[]{0f, 0.55f, 1f},
                new Color[]{new Color(255, 255, 255), new Color(222, 232, 246), new Color(160, 182, 218)}));
        g.fill(new Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2));
        g.setColor(new Color(120, 146, 190, 90));
        g.setStroke(new BasicStroke((float) Math.max(0.6, r * 0.05)));
        g.draw(new Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2));
    }

    // Рисует снеговика i в координатах фона. Новая часть «выскакивает» с лёгким пружинением.
    private void drawSnowman(Graphics2D g0, int i, long now) {
        int stage = smStage[i];
        if (stage <= 0) {
            return;
        }
        double u = snowmanUnit(smY[i]);
        double r1 = u;
        double r2 = 0.74 * u;
        double r3 = 0.56 * u;
        double x = smX[i];
        double y = smY[i];
        double cy1 = y - r1 * 0.95;
        double cy2 = cy1 - (r1 + r2) * 0.78;
        double cy3 = cy2 - (r2 + r3) * 0.78;
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        // тень на снегу
        g.setColor(new Color(90, 112, 160, 70));
        g.fill(new Ellipse2D.Double(x - r1 * 1.15, y - r1 * 0.25, r1 * 2.5, r1 * 0.62));

        long wiggle = now - smWiggleAt[i];
        if (wiggle < 900) {
            g.rotate(Math.sin(wiggle * 0.022) * 0.09 * (1 - wiggle / 900.0), x, y);
        }
        double age = now - smStageAt[i];
        double pop = age < 280 ? easeOutBack(age / 280.0) : 1;

        for (int k = 1; k <= stage; k++) {
            double sc = (k == stage) ? pop : 1;
            Graphics2D gs = (Graphics2D) g.create();
            if (k == 1) {
                gs.scale(1, 1);
                snowBall(gs, x, cy1, r1 * sc);
            } else if (k == 2) {
                snowBall(gs, x, cy2, r2 * sc);
            } else if (k == 3) {
                snowBall(gs, x, cy3, r3 * sc);
            } else if (k == 4) {
                gs.translate(x, cy3);
                gs.scale(sc, sc);
                gs.translate(-x, -cy3);
                drawSnowmanFace(gs, x, cy3, r3);
            } else {
                gs.translate(x, cy2);
                gs.scale(sc, sc);
                gs.translate(-x, -cy2);
                drawSnowmanBody(gs, x, cy2, r2, cy3, r3);
            }
            gs.dispose();
        }
        g.dispose();
    }

    // Шляпа, глаза-угольки, морковка и улыбка.
    private static void drawSnowmanFace(Graphics2D g, double x, double cy3, double r3) {
        g.setColor(new Color(0x2B2B33));
        g.fill(new Ellipse2D.Double(x - r3 * 0.34, cy3 - r3 * 0.28, r3 * 0.2, r3 * 0.2));
        g.fill(new Ellipse2D.Double(x + r3 * 0.14, cy3 - r3 * 0.28, r3 * 0.2, r3 * 0.2));
        for (int m = 0; m < 5; m++) {
            double a = 0.3 + m * 0.6 / 4.0 * Math.PI * 0.55;
            double mx0 = x + Math.cos(Math.PI * (0.25 + 0.5 * m / 4.0)) * r3 * 0.5;
            double my0 = cy3 + Math.sin(Math.PI * (0.25 + 0.5 * m / 4.0)) * r3 * 0.5 + r3 * 0.12;
            g.fill(new Ellipse2D.Double(mx0 - r3 * 0.05, my0 - r3 * 0.05, r3 * 0.1, r3 * 0.1));
        }
        java.awt.geom.Path2D.Double nose = new java.awt.geom.Path2D.Double();
        nose.moveTo(x - r3 * 0.06, cy3 - r3 * 0.02);
        nose.lineTo(x + r3 * 0.95, cy3 + r3 * 0.16);
        nose.lineTo(x - r3 * 0.06, cy3 + r3 * 0.2);
        nose.closePath();
        g.setColor(new Color(0xF28A1E));
        g.fill(nose);
        g.setColor(new Color(0xC25E0C));
        g.setStroke(new BasicStroke((float) Math.max(0.5, r3 * 0.03)));
        g.draw(new Line2D.Double(x + r3 * 0.2, cy3 + r3 * 0.03, x + r3 * 0.2, cy3 + r3 * 0.19));
        // цилиндр
        g.setColor(new Color(0x24242C));
        g.fill(new java.awt.geom.RoundRectangle2D.Double(x - r3 * 0.58, cy3 - r3 * 0.98, r3 * 1.16, r3 * 0.2, 4, 4));
        g.fill(new java.awt.geom.RoundRectangle2D.Double(x - r3 * 0.38, cy3 - r3 * 1.78, r3 * 0.76, r3 * 0.9, 4, 4));
        g.setColor(new Color(0xB8322F));
        g.fill(new java.awt.geom.Rectangle2D.Double(x - r3 * 0.38, cy3 - r3 * 1.12, r3 * 0.76, r3 * 0.16));
        g.setColor(new Color(255, 255, 255, 60));
        g.fill(new java.awt.geom.Rectangle2D.Double(x + r3 * 0.12, cy3 - r3 * 1.72, r3 * 0.1, r3 * 0.7));
    }

    // Шарф, пуговицы и руки-веточки.
    private static void drawSnowmanBody(Graphics2D g, double x, double cy2, double r2, double cy3, double r3) {
        double neckY = cy3 + r3 * 0.82;
        // руки
        g.setColor(new Color(0x6B4423));
        g.setStroke(new BasicStroke((float) Math.max(1, r2 * 0.09), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Double(x - r2 * 0.85, cy2 - r2 * 0.1, x - r2 * 1.9, cy2 - r2 * 0.75));
        g.draw(new Line2D.Double(x - r2 * 1.5, cy2 - r2 * 0.52, x - r2 * 1.55, cy2 - r2 * 0.95));
        g.draw(new Line2D.Double(x + r2 * 0.85, cy2 - r2 * 0.1, x + r2 * 1.9, cy2 - r2 * 0.55));
        g.draw(new Line2D.Double(x + r2 * 1.5, cy2 - r2 * 0.42, x + r2 * 1.6, cy2 - r2 * 0.8));
        // пуговицы
        g.setColor(new Color(0x2B2B33));
        for (int b = 0; b < 3; b++) {
            double by0 = cy2 - r2 * 0.32 + b * r2 * 0.42;
            g.fill(new Ellipse2D.Double(x - r2 * 0.09, by0 - r2 * 0.09, r2 * 0.18, r2 * 0.18));
        }
        // шарф
        g.setColor(new Color(0xC8312E));
        g.fill(new java.awt.geom.RoundRectangle2D.Double(x - r3 * 0.86, neckY - r3 * 0.16, r3 * 1.72, r3 * 0.36, 8, 8));
        g.fill(new java.awt.geom.RoundRectangle2D.Double(x + r3 * 0.28, neckY, r3 * 0.34, r3 * 1.15, 6, 6));
        g.setColor(new Color(0xF2D45C));
        g.fill(new java.awt.geom.Rectangle2D.Double(x + r3 * 0.28, neckY + r3 * 0.62, r3 * 0.34, r3 * 0.12));
        g.fill(new java.awt.geom.Rectangle2D.Double(x - r3 * 0.86 + r3 * 0.5, neckY - r3 * 0.12, r3 * 0.1, r3 * 0.28));
    }

    // ---------- Луна, звёзды и созвездия ----------

    // Попадает ли точка фона в крону большого дерева.
    private static boolean inCrown(double x, double y, double scale) {
        for (double[] c : CROWNS) {
            double ex = (x - c[0]) / (c[2] * scale);
            double ey = (y - c[1]) / (c[3] * scale);
            if (ex * ex + ey * ey < 1) {
                return true;
            }
        }
        return false;
    }

    // Подбирает свободное место на небе для звезды i (не на деревьях, не рядом с луной и другими звёздами).
    private void placeStar(int i, java.util.Random r) {
        for (int attempt = 0; attempt < 200; attempt++) {
            double x = 25 + r.nextDouble() * (BG_W - 50);
            double y = 18 + r.nextDouble() * 285;
            if (inCrown(x, y, 1.12) || Math.hypot(x - MOON_X, y - MOON_Y) < 70) {
                continue;
            }
            boolean free = true;
            for (int k = 0; k < STAR_N; k++) {
                if (k != i && stState[k] != 2 && Math.hypot(x - stX[k], y - stY[k]) < 55) {
                    free = false;
                    break;
                }
            }
            if (free) {
                stX[i] = x;
                stY[i] = y;
                return;
            }
        }
        stX[i] = BG_W / 2.0;
        stY[i] = 60;
    }

    private void buildStars() {
        java.util.Random r = new java.util.Random(5);
        for (int i = 0; i < STAR_N; i++) {
            stState[i] = 2;       // пока нет: расставляем по очереди, чтобы не пересекались
            placeStar(i, r);
            stState[i] = 0;
            stPhase[i] = r.nextDouble() * 6.28;
        }
        starsBuilt = true;
    }

    // Освещённая часть диска луны. phase: 1-3 растущая (свет справа), 4 полная, 5-7 старая (свет слева).
    private static java.awt.geom.Area moonLitArea(double cx, double cy, double r, int phase) {
        java.awt.geom.Area disc = new java.awt.geom.Area(new Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2));
        if (phase == 4) {
            return disc;
        }
        boolean waxing = phase < 4;
        double theta = phase * Math.PI / 4;
        double c = Math.cos(theta);            // > 0 у серпа, < 0 у выпуклой луны
        // Половина диска со стороны света.
        double half = waxing ? cx : cx - r;
        java.awt.geom.Area lit = new java.awt.geom.Area(disc);
        lit.intersect(new java.awt.geom.Area(new java.awt.geom.Rectangle2D.Double(half, cy - r, r, r * 2)));
        // Граница света и тени: эллипс с полуосью r*|cos|.
        double er = Math.abs(c) * r;
        java.awt.geom.Area terminator = new java.awt.geom.Area(new Ellipse2D.Double(cx - er, cy - r, er * 2, r * 2));
        if (c > 0) {
            lit.subtract(terminator);          // серп: вычитаем эллипс
        } else {
            lit.add(terminator);               // выпуклая: добавляем эллипс
        }
        return lit;
    }

    // Небо в экранных координатах: без кроны деревьев, стволов и всего, что ниже линии горизонта.
    private java.awt.geom.Area skyArea() {
        double horizon = screenY(425);
        java.awt.geom.Area sky = new java.awt.geom.Area(new java.awt.geom.Rectangle2D.Double(-5000, -5000, 10000 + w, horizon + 5000));
        for (double[] c : CROWNS) {
            double rx = c[2] * 1.12 * s;
            double ry = c[3] * 1.12 * s;
            sky.subtract(new java.awt.geom.Area(new Ellipse2D.Double(screenX(c[0]) - rx, screenY(c[1]) - ry, rx * 2, ry * 2)));
            sky.subtract(new java.awt.geom.Area(new java.awt.geom.Rectangle2D.Double(screenX(c[0]) - 34 * s, screenY(c[1]),
                    68 * s, 300 * s)));
        }
        return sky;
    }

    // Солнце: {x, y, радиус, высота над горизонтом} в экранных координатах.
    private double[] sunPos() {
        double e = DayCycle.sunElevation();
        double visibleTop = -oy / s;
        double cy = Math.max(visibleTop + 55, 425 - 260 * Math.max(-0.3, e));
        return new double[]{screenX(DayCycle.sunX()), screenY(cy), Math.max(26, 40 * s), e};
    }

    private long sunPokeAt = 0;

    private void pokeSun(double[] sun) {
        sunPokeAt = System.currentTimeMillis();
        Achievements.add("sun_poke", 1);
        Sounds.play("chime");
        for (int n = 0; n < 16; n++) {
            double angle = rnd.nextDouble() * 6.283;
            spawn(P_SPARK, sun[0] + Math.cos(angle) * sun[2], sun[1] + Math.sin(angle) * sun[2],
                    Math.cos(angle) * 90, Math.sin(angle) * 90, 0.9 + rnd.nextDouble() * 0.5, 3 * uiScale, 0xFFE9A0, 0);
        }
    }

    // Рисует солнце на небе: чем ниже, тем оранжевее и крупнее; за деревьями и горизонтом оно прячется.
    private void drawSun(Graphics2D g0) {
        double[] sun = sunPos();
        if (sun[3] < -0.3) {
            return;
        }
        Graphics2D g = (Graphics2D) g0.create();
        g.clip(skyArea());
        double low = 1 - Math.max(0, Math.min(1, sun[3] / 0.6));          // 1 у горизонта, 0 высоко
        double poke = Math.max(0, 1 - (System.currentTimeMillis() - sunPokeAt) / 700.0);
        double r = sun[2] * (1 + 0.18 * low + 0.12 * poke);
        int cr = 255;
        int cg = (int) (244 - 90 * low);
        int cb = (int) (190 - 120 * low);
        float halo = (float) (r * 3.4);
        double fade = Math.max(0, Math.min(1, (DayCycle.night() > 0.5 ? 1 - (DayCycle.night() - 0.5) / 0.3 : 1)));
        g.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, (float) Math.max(0, fade)));
        g.setPaint(new RadialGradientPaint((float) sun[0], (float) sun[1], halo, new float[]{0f, 0.3f, 1f},
                new Color[]{new Color(cr, cg, cb, 150), new Color(cr, cg, cb, 55), new Color(cr, cg, cb, 0)}));
        g.fill(new Ellipse2D.Double(sun[0] - halo, sun[1] - halo, halo * 2, halo * 2));
        // Лучи медленно вращаются.
        g.setColor(new Color(cr, cg, cb, 70));
        g.setStroke(new BasicStroke((float) (r * 0.12), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        for (int i = 0; i < 12; i++) {
            double a = time * 0.15 + i * Math.PI / 6;
            double len = r * (i % 2 == 0 ? 1.75 : 1.5);
            g.draw(new Line2D.Double(sun[0] + Math.cos(a) * r * 1.2, sun[1] + Math.sin(a) * r * 1.2,
                    sun[0] + Math.cos(a) * len, sun[1] + Math.sin(a) * len));
        }
        g.setPaint(new RadialGradientPaint((float) (sun[0] - r * 0.25), (float) (sun[1] - r * 0.25), (float) (r * 1.4),
                new float[]{0f, 0.7f, 1f}, new Color[]{new Color(255, 252, 230), new Color(cr, cg, cb), new Color(cr, cg - 30, cb - 40)}));
        g.fill(new Ellipse2D.Double(sun[0] - r, sun[1] - r, r * 2, r * 2));
        g.dispose();
    }

    // Положение и радиус луны на экране: {x, y, радиус}.
    private double[] moonPos() {
        double visibleTop = -oy / s;
        if (baseTheme == Settings.THEME_CYCLE) {
            double e = Math.max(-0.3, -DayCycle.sunElevation());          // высота луны над горизонтом
            double cy = Math.max(visibleTop + 55, 425 - 260 * e);
            return new double[]{screenX(DayCycle.moonX()), screenY(cy), Math.max(22, 34 * s)};
        }
        double by = Math.max(MOON_Y, visibleTop + 62);
        return new double[]{screenX(MOON_X), screenY(by), Math.max(22, 34 * s)};
    }

    // Экранное положение звезды i.
    private double starX(int i) {
        return screenX(stX[i]);
    }

    private double starY(int i) {
        return screenY(stY[i]);
    }

    // Светит ли звезда i в окне.
    private boolean starVisible(int i) {
        double sx0 = starX(i);
        double sy0 = starY(i);
        return stState[i] == 0 && sx0 > 8 && sx0 < w - 8 && sy0 > 8 && sy0 < h - 8;
    }

    // Звезда под курсором или -1.
    private int starAt(int x, int y) {
        int best = -1;
        double bestDist = 20 * uiScale;
        for (int i = 0; i < STAR_N; i++) {
            if (!starVisible(i)) {
                continue;
            }
            double d = Math.hypot(x - starX(i), y - starY(i));
            if (d < bestDist) {
                bestDist = d;
                best = i;
            }
        }
        return best;
    }

    // Ширина рисунка созвездия на экране.
    private double conWidth() {
        return Math.max(150, Math.min(300, 0.24 * w));
    }

    // Щелчок по звезде: обычная падает, «магическая» (золотая) рисует созвездие.
    private void touchStar(int i) {
        double sx0 = starX(i);
        double sy0 = starY(i);
        if (i < STAR_MAGIC) {
            double width = conWidth();
            double height = width / CON_ASPECT[CONSTELLATION];
            conCx = Math.max(width / 2 + 10, Math.min(w - width / 2 - 10, sx0));
            conCy = Math.max(height / 2 + 16, Math.min(h * 0.62, sy0 + height * 0.35));
            // Не налезаем на луну: если рамка созвездия задевает её, сдвигаем созвездие вбок.
            double[] moon = moonPos();
            double gap = moon[2] * 1.5 + 12;
            if (Math.abs(conCx - moon[0]) < width / 2 + gap && Math.abs(conCy - moon[1]) < height / 2 + gap) {
                double left = moon[0] - gap - width / 2;
                double right = moon[0] + gap + width / 2;
                if (left >= width / 2 + 10) {
                    conCx = left;
                } else {
                    conCx = Math.min(w - width / 2 - 10, right);
                }
            }
            conStart = System.currentTimeMillis();
            conType = CONSTELLATION;
            Achievements.addBit("const", CONSTELLATION);
            Sounds.play("magic");
            for (int n = 0; n < 10; n++) {
                spawn(P_SPARK, sx0, sy0, (rnd.nextDouble() - 0.5) * 120, (rnd.nextDouble() - 0.5) * 120, 0.9, 3 * uiScale,
                        0xFFE08A, 0);
            }
        } else {
            stState[i] = 1;
            stFx[i] = sx0;
            stFy[i] = sy0;
            double dir = rnd.nextBoolean() ? 1 : -1;
            stVx[i] = dir * (300 + rnd.nextDouble() * 160) * uiScale;
            stVy[i] = (230 + rnd.nextDouble() * 120) * uiScale;
            stLife[i] = 1.5;
            Achievements.add("stars", 1);
            Sounds.play("star_fall");
        }
    }

    // Качаем луну: она раскачивается как маятник и осыпает звёздной пылью.
    private void shakeMoon(double[] moon) {
        moonSwingAt = System.currentTimeMillis();
        Achievements.add("moon", 1);
        Sounds.play("moon");
        for (int n = 0; n < 14; n++) {
            double angle = rnd.nextDouble() * 6.283;
            spawn(P_SPARK, moon[0] + Math.cos(angle) * moon[2], moon[1] + Math.sin(angle) * moon[2],
                    Math.cos(angle) * 50, Math.sin(angle) * 50 + 20, 1.0 + rnd.nextDouble() * 0.6, 3 * uiScale, 0xFFF1B8, 60);
        }
    }

    // Двигает падающие звёзды и возвращает упавшие на небо.
    private void updateStars(double dt) {
        long now = System.currentTimeMillis();
        for (int i = 0; i < STAR_N; i++) {
            if (stState[i] == 1) {
                stFx[i] += stVx[i] * dt;
                stFy[i] += stVy[i] * dt;
                stLife[i] -= dt;
                for (int n = 0; n < 2; n++) {
                    spawn(P_SPARK, stFx[i] - stVx[i] * 0.01 * n, stFy[i] - stVy[i] * 0.01 * n,
                            (rnd.nextDouble() - 0.5) * 20, (rnd.nextDouble() - 0.5) * 20, 0.6, 2.8 * uiScale, 0xCFE6FF, 0);
                }
                if (stLife[i] <= 0) {
                    stState[i] = 2;
                    stBack[i] = now + 14000 + (long) (rnd.nextDouble() * 8000);
                }
            } else if (stState[i] == 2 && now >= stBack[i]) {
                placeStar(i, rnd);
                stState[i] = 0;
            }
        }
    }

    // Четырёхконечная звезда с мягким свечением.
    private static void drawTwinkle(Graphics2D g, double x, double y, double r, int rgb, double a) {
        int cr = (rgb >> 16) & 255;
        int cg = (rgb >> 8) & 255;
        int cb = rgb & 255;
        float glow = (float) (r * 3.4);
        g.setPaint(new RadialGradientPaint((float) x, (float) y, glow, new float[]{0f, 1f},
                new Color[]{new Color(cr, cg, cb, (int) (130 * a)), new Color(cr, cg, cb, 0)}));
        g.fill(new Ellipse2D.Double(x - glow, y - glow, glow * 2, glow * 2));
        java.awt.geom.Path2D.Double star = new java.awt.geom.Path2D.Double();
        for (int k = 0; k < 8; k++) {
            double ang = -Math.PI / 2 + k * Math.PI / 4;
            double rr = (k % 2 == 0 ? 1.0 : 0.28) * r;
            double px0 = x + Math.cos(ang) * rr;
            double py0 = y + Math.sin(ang) * rr;
            if (k == 0) {
                star.moveTo(px0, py0);
            } else {
                star.lineTo(px0, py0);
            }
        }
        star.closePath();
        g.setColor(new Color(255, 255, 255, (int) (255 * Math.min(1, a))));
        g.fill(star);
    }

    // Рисует луну, звёзды и созвездие. Вызывается после затемнения, поэтому они светят.
    private void drawNightSky(Graphics2D g0) {
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        long now = System.currentTimeMillis();

        // Звёзды: обычные бело-голубые, «магические» золотые и крупнее.
        for (int i = 0; i < STAR_N; i++) {
            if (stState[i] == 1) {
                drawTwinkle(g, stFx[i], stFy[i], 7 * uiScale, 0xCFE6FF, Math.min(1, stLife[i] * 2));
            } else if (starVisible(i)) {
                double tw = 0.72 + 0.28 * Math.sin(time * 2.1 + stPhase[i]);
                if (i < STAR_MAGIC) {
                    drawTwinkle(g, starX(i), starY(i), (5.2 + 1.6 * tw) * uiScale, 0xFFE08A, 0.85 + 0.15 * tw);
                } else {
                    drawTwinkle(g, starX(i), starY(i), (3.6 + 1.6 * tw) * uiScale, 0xDCEBFF, 0.7 + 0.3 * tw);
                }
            }
        }

        // Луна: качается как маятник вокруг точки над ней.
        double[] moon = moonPos();
        double mx0 = moon[0];
        double my0 = moon[1];
        double r = moon[2];
        double swingT = (now - moonSwingAt) / 1000.0;
        double angle = moonSwingAt == 0 ? 0 : 0.42 * Math.exp(-swingT / 1.5) * Math.sin(swingT * 6.4);
        double pivotY = my0 - r * 3.4;
        Graphics2D gm = (Graphics2D) g.create();
        if (baseTheme == Settings.THEME_CYCLE) {
            gm.clip(skyArea());          // луна заходит за горизонт и за деревья
        }
        if (moonSwingAt != 0 && swingT < 4) {
            double a = Math.max(0, 1 - swingT / 3.5) * 0.5;
            gm.rotate(angle, mx0, pivotY);
            gm.setColor(new Color(255, 241, 184, (int) (110 * a * 2)));
            gm.setStroke(new BasicStroke(1.2f));
            gm.draw(new Line2D.Double(mx0, pivotY, mx0, my0 - r));
        } else {
            gm.rotate(angle, mx0, pivotY);
        }
        int phase = baseTheme == Settings.THEME_CYCLE ? DayCycle.moonPhase() : Settings.getEveningPhase();
        if (baseTheme == Settings.THEME_CYCLE && nightFx() > 0.5) {
            Achievements.addBit("phases", phase);       // луна этой фазы видна на небе
        }
        double lit = (1 - Math.cos(phase * Math.PI / 4)) / 2;            // какая доля диска освещена
        float halo = (float) (r * 2.8);
        double pulse = (0.9 + 0.1 * Math.sin(time * 1.3)) * (0.2 + 0.8 * lit);   // у тонкого серпа свечение слабее
        gm.setPaint(new RadialGradientPaint((float) mx0, (float) my0, halo, new float[]{0f, 0.35f, 1f},
                new Color[]{new Color(255, 244, 200, (int) (120 * pulse)), new Color(255, 236, 170, (int) (46 * pulse)),
                        new Color(255, 236, 170, 0)}));
        gm.fill(new Ellipse2D.Double(mx0 - halo, my0 - halo, halo * 2, halo * 2));
        // Тёмная часть диска едва видна (пепельный свет).
        gm.setColor(new Color(70, 76, 110, 110));
        gm.fill(new Ellipse2D.Double(mx0 - r, my0 - r, r * 2, r * 2));
        if (phase != 0) {
            java.awt.geom.Area litArea = moonLitArea(mx0, my0, r, phase);
            Graphics2D gl = (Graphics2D) gm.create();
            gl.clip(litArea);
            gl.setPaint(new RadialGradientPaint((float) (mx0 - r * 0.3), (float) (my0 - r * 0.3), (float) (r * 1.5),
                    new float[]{0f, 0.6f, 1f},
                    new Color[]{new Color(255, 250, 226), new Color(240, 228, 186), new Color(206, 192, 148)}));
            gl.fill(new Ellipse2D.Double(mx0 - r, my0 - r, r * 2, r * 2));
            gl.setColor(new Color(150, 136, 100, 70));
            double[][] craters = {{0.28, -0.22, 0.24}, {-0.30, 0.18, 0.2}, {0.1, 0.42, 0.15}, {-0.1, -0.5, 0.12}, {0.52, 0.2, 0.1}};
            for (double[] c : craters) {
                gl.fill(new Ellipse2D.Double(mx0 + c[0] * r - c[2] * r, my0 + c[1] * r - c[2] * r, c[2] * r * 2, c[2] * r * 2));
            }
            gl.dispose();
        }
        gm.dispose();

        // Созвездие: точки загораются по очереди, потом линии, потом всё гаснет.
        if (conStart != 0) {
            double t = (now - conStart) / 1000.0;
            if (t > 5.6) {
                conStart = 0;
            } else {
                double fade = t > 4.8 ? Math.max(0, (5.6 - t) / 0.8) : 1;
                double width = conWidth();
                double height = width / CON_ASPECT[conType];
                double[][] pts = CON_POINTS[conType];
                int[][] edges = CON_EDGES[conType];
                double[] px0 = new double[pts.length];
                double[] py0 = new double[pts.length];
                for (int k = 0; k < pts.length; k++) {
                    px0[k] = conCx - width / 2 + pts[k][0] * width;
                    py0[k] = conCy - height / 2 + pts[k][1] * height;
                }
                g.setStroke(new BasicStroke((float) Math.max(1.2, 1.6 * uiScale), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                for (int[] e : edges) {
                    double start = 0.25 + Math.max(e[0], e[1]) * 0.14;
                    double p = Math.max(0, Math.min(1, (t - start) / 0.4));
                    if (p <= 0) {
                        continue;
                    }
                    double ex = px0[e[0]] + (px0[e[1]] - px0[e[0]]) * p;
                    double ey = py0[e[0]] + (py0[e[1]] - py0[e[0]]) * p;
                    g.setColor(new Color(255, 232, 150, (int) (170 * fade)));
                    g.draw(new Line2D.Double(px0[e[0]], py0[e[0]], ex, ey));
                }
                for (int k = 0; k < pts.length; k++) {
                    double p = Math.max(0, Math.min(1, (t - k * 0.14) / 0.3));
                    if (p > 0) {
                        double tw = 0.8 + 0.2 * Math.sin(time * 4 + k);
                        drawTwinkle(g, px0[k], py0[k], (4 + 3 * easeOutBack(p)) * tw * uiScale, 0xFFEFB0, fade);
                    }
                }
                g.setFont(MenuStyle.font(Font.ITALIC | Font.BOLD, 16));
                String label = CONSTELLATION_NAMES[conType];
                int labelW = g.getFontMetrics().stringWidth(label);
                double labelA = Math.max(0, Math.min(1, (t - 1.2) / 0.6)) * fade;
                g.setColor(new Color(255, 236, 170, (int) (230 * labelA)));
                g.drawString(label, (int) (conCx - labelW / 2.0), (int) (conCy + height / 2 + 28));
            }
        }
        g.dispose();
    }

    // ---------- Рисование: нижний слой ----------

    // Рисуется сразу после фона (под полем): грибы, цветы, яблоки, падающие яблоки, тьма с фонариком.
    public void paintBack(Graphics2D g0) {
        setViewport();
        checkTheme();
        if (orig == null || w <= 0 || !Settings.isEffects()) {
            return;
        }
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);

        if (theme == Settings.THEME_RAIN) {
            rain.setView(w, h, ox, oy, s, uiScale);
            rain.paintBack(g);
        }
        {
            Graphics2D gr = (Graphics2D) g.create();
            gr.translate(ox, oy);
            gr.scale(s, s);
            runners.paint(gr, Skins.current(true), Skins.current(false));
            gr.dispose();
        }
        if (theme != Settings.THEME_WINTER) {
            Graphics2D gb = (Graphics2D) g.create();
            gb.translate(ox, oy);
            gb.scale(s, s);          // дальше рисуем в координатах фона
            long now = System.currentTimeMillis();
            for (int[] box : MUSHROOMS) {
                drawMushroom(gb, box);
            }
            for (int i = 0; i < FLOWER_COUNT; i++) {
                if (!flGone[i]) {
                    drawFlower(gb, i, now);
                }
            }
            for (int i = 0; i < APPLE_X.length; i++) {
                if (!appleGone[i]) {
                    double grow = appleBorn[i] == 0 ? 1 : Math.min(1, (System.currentTimeMillis() - appleBorn[i]) / 900.0);
                    drawApple(gb, APPLE_X[i], APPLE_Y[i], APPLE_R * (0.3 + 0.7 * grow), 0, (float) grow);
                }
            }
            for (int i = 0; i < FALL_MAX; i++) {
                if (fallState[i] != 0) {
                    drawFallenApple(gb, i, now);
                }
            }
            gb.dispose();
        }

        if (theme == Settings.THEME_WINTER) {
            Graphics2D gb = (Graphics2D) g.create();
            gb.translate(ox, oy);
            gb.scale(s, s);
            long now = System.currentTimeMillis();
            Integer[] order = {0, 1, 2};
            java.util.Arrays.sort(order, (a, b) -> Double.compare(smY[a], smY[b]));   // дальние рисуем первыми
            for (int i : order) {
                drawSnowman(gb, i, now);
            }
            gb.dispose();
            drawSnowLayer(g, 0, 0.4);          // дальний снег: мелкий, под игровым полем
        }

        if (baseTheme == Settings.THEME_CYCLE) {
            drawSun(g);
        }
        if (theme == Settings.THEME_EVENING) {
            Graphics2D gn = (Graphics2D) g.create();
            gn.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, (float) nightFx()));
            drawFlashlight(gn);
            drawNightSky(gn);         // луна и звёзды светят поверх темноты
            gn.dispose();
        }
        g.dispose();
    }

    // Падающее или лежащее яблоко (рисуем в координатах фона).
    private void drawFallenApple(Graphics2D g, int i, long now) {
        double alpha = 1;
        if (fallState[i] == 2) {
            long rest = now - fallRestStart[i];
            if (rest > APPLE_REST_MS) {
                alpha = Math.max(0, 1 - (rest - APPLE_REST_MS) / 1500.0);
            }
        }
        // Тень на земле: чем ближе яблоко к земле, тем она темнее.
        double near = fallState[i] == 2 ? 1 : Math.max(0, 1 - (fallGround[i] - fallY[i]) / 260.0);
        g.setColor(new Color(0, 0, 0, (int) (70 * near * alpha)));
        g.fill(new Ellipse2D.Double(fallX[i] - APPLE_R * (0.6 + 0.5 * near), fallGround[i] + APPLE_R * 0.55,
                APPLE_R * 2 * (0.6 + 0.5 * near), APPLE_R * 0.7));
        drawApple(g, fallX[i], fallY[i], APPLE_R, fallRot[i], (float) alpha);
    }

    // Рисует яблоко: красный шарик с бликом, черенком и листиком.
    private void drawApple(Graphics2D g0, double cx, double cy, double r, double rot, float alpha) {
        Graphics2D g = (Graphics2D) g0.create();
        g.rotate(rot, cx, cy);
        g.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, alpha));
        double dim = dimF(0.72);
        // Форма: две лёгкие «щёчки» сверху, ямка у черешка, сужение к низу.
        java.awt.geom.Path2D body = new java.awt.geom.Path2D.Double();
        body.moveTo(cx, cy - r * 0.78);
        body.curveTo(cx + r * 0.35, cy - r * 1.12, cx + r * 1.12, cy - r * 0.9, cx + r * 1.03, cy - r * 0.05);
        body.curveTo(cx + r * 0.98, cy + r * 0.7, cx + r * 0.5, cy + r * 1.05, cx, cy + r * 0.98);
        body.curveTo(cx - r * 0.5, cy + r * 1.05, cx - r * 0.98, cy + r * 0.7, cx - r * 1.03, cy - r * 0.05);
        body.curveTo(cx - r * 1.12, cy - r * 0.9, cx - r * 0.35, cy - r * 1.12, cx, cy - r * 0.78);
        body.closePath();
        // мягкая тень под яблоком
        g.setColor(new Color(0, 0, 0, 40));
        g.fill(new Ellipse2D.Double(cx - r * 0.8, cy + r * 0.85, r * 1.6, r * 0.34));
        // основной цвет с объёмом: свет сверху слева
        int variety = (int) (Math.abs(Math.round(cx * 7 + cy * 13)) % 3);     // красные, тёмно-красные и жёлто-красные яблоки
        int[][] pal = {{0xF2584A, 0xD8322F, 0xA3202A, 0x6E1420}, {0xE04A48, 0xB32630, 0x861A28, 0x5A1020}, {0xF4A34A, 0xE0572F, 0xB63A26, 0x7A2418}};
        g.setPaint(new RadialGradientPaint((float) (cx - r * 0.38), (float) (cy - r * 0.42), (float) (r * 1.7),
                new float[]{0f, 0.35f, 0.8f, 1f},
                new Color[]{shade(pal[variety][0], dim), shade(pal[variety][1], dim), shade(pal[variety][2], dim), shade(pal[variety][3], dim)}));
        g.fill(body);
        java.awt.Shape oldClip = g.getClip();
        g.clip(body);
        // жёлто-зелёный румянец у черешка и полосатость бока
        g.setPaint(new RadialGradientPaint((float) (cx + r * 0.2), (float) (cy - r * 0.95), (float) (r * 1.0),
                new float[]{0f, 1f}, new Color[]{new Color(214, 190, 60, (int) (110 * dim)), new Color(214, 190, 60, 0)}));
        g.fill(new Ellipse2D.Double(cx - r * 1.2, cy - r * 1.9, r * 2.8, r * 1.9));
        g.setStroke(new BasicStroke((float) Math.max(0.5, r * 0.07)));
        g.setColor(new Color(120, 20, 30, (int) (60 * dim)));
        for (int k = -2; k <= 2; k++) {
            g.draw(new java.awt.geom.QuadCurve2D.Double(cx + k * r * 0.2, cy - r * 0.6,
                    cx + k * r * 0.42, cy + r * 0.1, cx + k * r * 0.3, cy + r * 0.95));
        }
        // светлые точки-чечевички
        g.setColor(new Color(255, 230, 180, (int) (110 * dim)));
        double[][] dots = {{-0.5, 0.1}, {0.3, 0.35}, {0.55, -0.2}, {-0.2, 0.6}, {0.05, -0.1}, {-0.65, 0.45}};
        for (double[] d : dots) {
            g.fill(new Ellipse2D.Double(cx + d[0] * r - r * 0.04, cy + d[1] * r - r * 0.04, r * 0.08, r * 0.08));
        }
        // тёмная ямка вокруг черешка
        g.setPaint(new RadialGradientPaint((float) cx, (float) (cy - r * 0.8), (float) (r * 0.5),
                new float[]{0f, 1f}, new Color[]{new Color(60, 12, 18, (int) (150 * dim)), new Color(60, 12, 18, 0)}));
        g.fill(new Ellipse2D.Double(cx - r * 0.6, cy - r * 1.3, r * 1.2, r * 1.0));
        g.setClip(oldClip);
        // блики
        g.setPaint(new RadialGradientPaint((float) (cx - r * 0.42), (float) (cy - r * 0.42), (float) (r * 0.55),
                new float[]{0f, 1f}, new Color[]{new Color(255, 255, 255, 150), new Color(255, 255, 255, 0)}));
        g.fill(new Ellipse2D.Double(cx - r * 0.97, cy - r * 0.97, r * 1.1, r * 1.1));
        g.setColor(new Color(255, 255, 255, 190));
        g.fill(new Ellipse2D.Double(cx - r * 0.6, cy - r * 0.62, r * 0.26, r * 0.14));
        // контур
        g.setColor(shade(0x701622, dim));
        g.setStroke(new BasicStroke((float) Math.max(0.5, r * 0.07)));
        g.draw(body);
        // черешок
        g.setColor(shade(0x5A3A1E, dim));
        g.setStroke(new BasicStroke((float) (r * 0.15), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new java.awt.geom.QuadCurve2D.Double(cx, cy - r * 0.75, cx + r * 0.05, cy - r * 1.2, cx + r * 0.3, cy - r * 1.5));
        // листик с прожилкой
        java.awt.geom.Path2D leaf = new java.awt.geom.Path2D.Double();
        double lx = cx + r * 0.22;
        double ly = cy - r * 1.28;
        leaf.moveTo(lx, ly);
        leaf.curveTo(lx + r * 0.3, ly - r * 0.5, lx + r * 0.85, ly - r * 0.45, lx + r * 1.0, ly - r * 0.12);
        leaf.curveTo(lx + r * 0.7, ly + r * 0.18, lx + r * 0.25, ly + r * 0.2, lx, ly);
        leaf.closePath();
        g.setPaint(new GradientPaint((float) lx, (float) ly, shade(0x7BC25A, dim), (float) (lx + r), (float) (ly - r * 0.2), shade(0x3F8A3A, dim)));
        g.fill(leaf);
        g.setColor(shade(0x2F6A2C, dim));
        g.setStroke(new BasicStroke((float) Math.max(0.4, r * 0.05)));
        g.draw(new java.awt.geom.QuadCurve2D.Double(lx, ly, lx + r * 0.5, ly - r * 0.2, lx + r * 0.95, ly - r * 0.12));
        g.dispose();
    }

    private static Color shade(int rgb, double f) {
        int r = (int) (((rgb >> 16) & 255) * f);
        int gr = (int) (((rgb >> 8) & 255) * f);
        int b = (int) ((rgb & 255) * f);
        return new Color(r, gr, b);
    }

    // Вечер: фон затемнён, а вокруг курсора светлое тёплое пятно («фонарик»).
    private void drawFlashlight(Graphics2D g) {
        double cx = hasMouse ? mx : w / 2.0;
        double cy = hasMouse ? my : h / 3.0;
        float r = (float) (Math.max(150, Math.min(340, 0.17 * Math.max(w, h))) * (1 + 0.012 * Math.sin(time * 9)));
        Color warm = new Color(255, 232, 160, 46);
        Color clear = new Color(255, 232, 160, 0);
        Color mid = new Color(4, 8, 26, 70);
        Color dark = new Color(4, 8, 26, 155);
        g.setPaint(new RadialGradientPaint((float) cx, (float) cy, r, new float[]{0f, 0.42f, 0.78f, 1f},
                new Color[]{warm, clear, mid, dark}));
        g.fillRect(0, 0, w, h);
    }

    // ---------- Рисование: верхний слой ----------

    // Рисуется поверх всего: снег, бабочки, светлячки и частицы.
    public void paintFront(Graphics2D g0) {
        setViewport();
        if (orig == null || w <= 0 || !initDone || !Settings.isEffects()) {
            if (w > 0) {
                Achievements.paintToast(g0, w);     // уведомление о достижении показываем и без эффектов
            }
            return;
        }
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        if (theme == Settings.THEME_WINTER) {
            drawSnowLayer(g, 0.4, 1.01);        // ближний снег: поверх всего
        } else if (theme == Settings.THEME_DAY) {
            if (baseTheme == Settings.THEME_CYCLE) {
                g.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER,
                        (float) Math.max(0, Math.min(1, (0.5 - DayCycle.night()) / 0.3))));
            }
            for (int i = 0; i < BUTTERFLIES; i++) {
                drawButterfly(g, i);
            }
        } else if (theme == Settings.THEME_RAIN) {
            rain.setView(w, h, ox, oy, s, uiScale);
            rain.paintFront(g, hasMouse, mx, my);
        } else {
            g.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER,
                    (float) (baseTheme == Settings.THEME_CYCLE
                            ? Math.max(0, Math.min(1, (DayCycle.night() - 0.5) / 0.3)) : 1)));
            drawFireflies(g);
            g.setComposite(java.awt.AlphaComposite.SrcOver);
        }
        drawParticles(g);
        g.dispose();
        Achievements.paintToast(g0, w);
    }

    // Рисует снежинки с глубиной от minDepth до maxDepth:
    // далёкие мелкими точками, средние кристалликами, самые близкие крупными размытыми пятнами.
    private void drawSnowLayer(Graphics2D g, double minDepth, double maxDepth) {
        for (int i = 0; i < SNOW_COUNT; i++) {
            double depth = sDepth[i];
            if (depth < minDepth || depth >= maxDepth) {
                continue;
            }
            if (depth > 0.8) {
                // Передний план: большое мягкое пятно (как «боке»).
                double near = (depth - 0.8) / 0.2;
                float radius = (float) ((6 + near * 9) * uiScale);
                int a = (int) (120 + near * 70);
                g.setPaint(new RadialGradientPaint((float) sx[i], (float) sy[i], radius, new float[]{0f, 0.6f, 1f},
                        new Color[]{new Color(255, 255, 255, a), new Color(238, 245, 255, a / 2), new Color(220, 232, 250, 0)}));
                g.fill(new Ellipse2D.Double(sx[i] - radius, sy[i] - radius, radius * 2, radius * 2));
            } else if (depth > 0.5) {
                // Середина: шестилучевой кристаллик с голубоватой тенью (виден и на белом).
                double size = (2.4 + (depth - 0.5) * 6) * uiScale;
                double rot = sPhase[i] * 0.3;
                for (int pass = 0; pass < 2; pass++) {
                    g.setColor(pass == 0 ? new Color(150, 178, 220, 110) : new Color(255, 255, 255, 235));
                    g.setStroke(new BasicStroke((float) Math.max(1, size * (pass == 0 ? 0.34 : 0.2)), BasicStroke.CAP_ROUND,
                            BasicStroke.JOIN_ROUND));
                    for (int arm = 0; arm < 3; arm++) {
                        double ang = rot + arm * Math.PI / 3;
                        double dx = Math.cos(ang) * size;
                        double dy = Math.sin(ang) * size;
                        g.draw(new Line2D.Double(sx[i] - dx, sy[i] - dy, sx[i] + dx, sy[i] + dy));
                    }
                }
            } else {
                // Задний план: мелкие точки, чем дальше, тем тусклее.
                double size = (1.2 + depth * 2.2) * uiScale;
                g.setColor(new Color(255, 255, 255, (int) (95 + depth * 140)));
                g.fill(new Ellipse2D.Double(sx[i] - size / 2, sy[i] - size / 2, size, size));
            }
        }
    }

    private void drawButterfly(Graphics2D g0, int i) {
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        double sc = uiScale;
        double flap = 0.2 + 0.8 * Math.abs(Math.cos(bPhase[i]));
        double heading = Math.atan2(bvy[i], bvx[i]) + Math.PI / 2;
        // тень на земле
        g.setColor(new Color(0, 0, 0, 22));
        g.fill(new Ellipse2D.Double(bx[i] - 9 * sc, by[i] + 14 * sc, 18 * sc * (0.5 + 0.5 * flap), 5 * sc));
        g.translate(bx[i], by[i]);
        g.rotate(heading);
        int[] speciesColor = {0xEE7B1C, 0x3F86E0, 0x7A2A2A, 0xF2D13B};
        Color wing = new Color(speciesColor[i % 4]);
        Color wingLight = new Color(Math.min(255, wing.getRed() + 70), Math.min(255, wing.getGreen() + 70), Math.min(255, wing.getBlue() + 70));
        Color wingDark = new Color(wing.getRed() / 2, wing.getGreen() / 2, wing.getBlue() / 2);
        double big = 15 * sc;
        for (int side = -1; side <= 1; side += 2) {
            AffineTransform keep = g.getTransform();
            g.scale(side * flap, 1);
            // заднее крыло: округлое с «хвостиком»
            java.awt.geom.Path2D hind = new java.awt.geom.Path2D.Double();
            hind.moveTo(0, -1 * sc);
            hind.curveTo(big * 0.5, -1 * sc, big * 0.95, big * 0.2, big * 0.8, big * 0.7);
            hind.curveTo(big * 0.72, big * 1.0, big * 0.5, big * 0.95, big * 0.4, big * 1.05);
            hind.curveTo(big * 0.25, big * 0.85, 0, big * 0.55, 0, 0);
            hind.closePath();
            java.awt.geom.Path2D fore = new java.awt.geom.Path2D.Double();
            fore.moveTo(0, -2 * sc);
            fore.curveTo(big * 0.35, -big * 1.0, big * 1.1, -big * 1.15, big * 1.25, -big * 0.7);
            fore.curveTo(big * 1.3, -big * 0.25, big * 0.8, big * 0.1, 0, big * 0.12);
            fore.closePath();
            int sp = i % 4;      // 0 монарх, 1 голубянка, 2 адмирал, 3 махаон
            Color forePrimary = sp == 2 ? new Color(0x2B1A16) : wing;
            Color hindPrimary = sp == 2 ? new Color(0x2B1A16) : wing;
            if (sp == 1) {      // голубой отлив: к краю темнее, у тела ярче
                g.setPaint(new GradientPaint(0f, 0f, wingLight, (float) (big * 1.1), (float) (-big * 0.4), wingDark));
            } else {
                g.setPaint(new GradientPaint(0f, 0f, wingDark, (float) (big * 0.9), (float) (big * 0.5), hindPrimary == wing ? wingLight : hindPrimary));
            }
            if (sp == 3) {      // хвостики махаона
                hind.moveTo(big * 0.4, big * 1.0);
                hind.lineTo(big * 0.55, big * 1.45);
                hind.lineTo(big * 0.7, big * 0.95);
            }
            g.fill(hind);
            if (sp == 1) {
                g.setPaint(new GradientPaint(0f, 0f, wingLight, (float) (big * 1.2), (float) (-big * 0.5), wingDark));
            } else {
                g.setPaint(new GradientPaint(0f, 0f, wingDark, (float) (big * 1.1), (float) (-big * 0.5), forePrimary == wing ? wing : forePrimary));
            }
            g.fill(fore);
            java.awt.Shape clip0 = g.getClip();
            java.awt.geom.Area both = new java.awt.geom.Area(fore);
            both.add(new java.awt.geom.Area(hind));
            g.clip(both);
            g.setStroke(new BasicStroke((float) (0.6 * sc)));
            if (sp == 0) {
                // монарх: чёрные жилки, широкая чёрная кайма с белыми точками
                g.setColor(new Color(20, 12, 8, 190));
                for (int v = 0; v < 6; v++) {
                    g.draw(new Line2D.Double(1 * sc, -0.5 * sc, big * 1.2, -big * (1.0 - v * 0.22)));
                }
                g.setStroke(new BasicStroke((float) (3.2 * sc)));
                g.draw(fore);
                g.draw(hind);
                g.setColor(new Color(255, 255, 255, 220));
                for (int v = 0; v < 7; v++) {
                    g.fill(new Ellipse2D.Double(big * (0.35 + v * 0.12), -big * (1.0 - v * 0.04) + v * 0.3 * sc, 1.5 * sc, 1.5 * sc));
                }
                g.fill(new Ellipse2D.Double(big * 0.55, big * 0.8, 1.5 * sc, 1.5 * sc));
            } else if (sp == 1) {
                // голубянка: тёмная кайма и белая бахрома, переливчатая полоска
                g.setColor(new Color(255, 255, 255, 60));
                g.setStroke(new BasicStroke((float) (2.0 * sc)));
                g.draw(new java.awt.geom.QuadCurve2D.Double(big * 0.15, -big * 0.15, big * 0.6, -big * 0.75, big * 1.05, -big * 0.8));
                g.setColor(new Color(10, 20, 60, 200));
                g.setStroke(new BasicStroke((float) (3.0 * sc)));
                g.draw(fore);
                g.draw(hind);
                g.setColor(new Color(255, 255, 255, 190));
                g.setStroke(new BasicStroke((float) (0.8 * sc), BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 1f, new float[]{(float) (1.6 * sc), (float) (1.2 * sc)}, 0f));
                g.draw(fore);
                g.draw(hind);
            } else if (sp == 2) {
                // адмирал: тёмные крылья, красная полоса по диагонали, белые пятна у вершины
                g.setColor(new Color(0xD8321E));
                g.setStroke(new BasicStroke((float) (3.4 * sc), BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND));
                g.draw(new java.awt.geom.QuadCurve2D.Double(big * 0.25, -big * 0.2, big * 0.7, -big * 0.5, big * 1.15, -big * 0.45));
                g.draw(new java.awt.geom.QuadCurve2D.Double(big * 0.35, big * 0.75, big * 0.55, big * 0.85, big * 0.65, big * 0.65));
                g.setColor(new Color(255, 255, 255, 235));
                g.fill(new Ellipse2D.Double(big * 0.8, -big * 1.0, 2.8 * sc, 2.0 * sc));
                g.fill(new Ellipse2D.Double(big * 1.0, -big * 0.82, 2.0 * sc, 1.6 * sc));
                g.fill(new Ellipse2D.Double(big * 0.7, -big * 0.85, 1.6 * sc, 1.4 * sc));
            } else {
                // махаон: чёрные полосы по жёлтому, синие пятна на задних крыльях
                g.setColor(new Color(20, 14, 10, 230));
                g.setStroke(new BasicStroke((float) (1.6 * sc)));
                for (int v = 0; v < 4; v++) {
                    g.draw(new Line2D.Double(1 * sc, -0.5 * sc, big * 1.1, -big * (0.95 - v * 0.27)));
                }
                g.setStroke(new BasicStroke((float) (3.0 * sc)));
                g.draw(fore);
                g.draw(hind);
                g.setColor(new Color(0x3C7ADC));
                for (int v = 0; v < 3; v++) {
                    g.fill(new Ellipse2D.Double(big * (0.3 + v * 0.18), big * (0.62 - v * 0.04), 2.2 * sc, 1.6 * sc));
                }
                g.setColor(new Color(0xE8741E));
                g.fill(new Ellipse2D.Double(big * 0.62, big * 0.72, 1.8 * sc, 1.8 * sc));
            }
            // чешуйчатый блеск у основания крыльев
            g.setPaint(new RadialGradientPaint(new java.awt.geom.Point2D.Double(big * 0.15, -big * 0.1), (float) (big * 0.7),
                    new float[]{0f, 1f}, new Color[]{new Color(20, 14, 10, 150), new Color(20, 14, 10, 0)}));
            g.fill(new Ellipse2D.Double(-big * 0.6, -big * 0.8, big * 1.5, big * 1.6));
            g.setClip(clip0);
            g.setColor(new Color(20, 14, 10, 150));
            g.setStroke(new BasicStroke((float) (0.9 * sc), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.draw(fore);
            g.draw(hind);
            g.setTransform(keep);
        }
        // тельце: грудка, брюшко, голова, усики с булавками
        g.setColor(new Color(0x3B2A1E));
        g.fill(new Ellipse2D.Double(-1.8 * sc, -5.5 * sc, 3.6 * sc, 5 * sc));
        g.fill(new Ellipse2D.Double(-1.4 * sc, -0.8 * sc, 2.8 * sc, 9 * sc));
        g.setColor(new Color(0x5C4330));
        g.fill(new Ellipse2D.Double(-1.5 * sc, -8 * sc, 3 * sc, 3 * sc));
        g.setColor(new Color(0x2A1D14));
        g.setStroke(new BasicStroke((float) (0.7 * sc), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new java.awt.geom.QuadCurve2D.Double(-0.6 * sc, -7.8 * sc, -2 * sc, -12 * sc, -4.2 * sc, -12.8 * sc));
        g.draw(new java.awt.geom.QuadCurve2D.Double(0.6 * sc, -7.8 * sc, 2 * sc, -12 * sc, 4.2 * sc, -12.8 * sc));
        g.fill(new Ellipse2D.Double(-5 * sc, -13.6 * sc, 1.8 * sc, 1.8 * sc));
        g.fill(new Ellipse2D.Double(3.2 * sc, -13.6 * sc, 1.8 * sc, 1.8 * sc));
        g.dispose();
    }

    private void drawFireflies(Graphics2D g) {
        for (int i = 0; i < FIREFLIES; i++) {
            double pulse = 0.5 + 0.5 * Math.sin(fPhase[i] * 2.2);
            double glow = 0.25 + 0.75 * pulse;
            double radius = (13 + 9 * pulse) * uiScale;
            if (fFlash[i] > 0) {
                glow = 1;
                radius = (30 + 20 * fFlash[i]) * uiScale;
            }
            double u = uiScale;
            double tilt = Math.sin(fPhase[i] * 0.7) * 0.5;
            g.setPaint(new RadialGradientPaint((float) fx[i], (float) (fy[i] + 3 * u), (float) radius, new float[]{0f, 1f},
                    new Color[]{new Color(235, 255, 130, (int) (170 * glow)), new Color(235, 255, 130, 0)}));
            g.fill(new Ellipse2D.Double(fx[i] - radius, fy[i] + 3 * u - radius, radius * 2, radius * 2));
            AffineTransform keep = g.getTransform();
            g.translate(fx[i], fy[i]);
            g.rotate(tilt);
            // крылышки: быстро машут
            double beat = 0.4 + 0.6 * Math.abs(Math.sin(fPhase[i] * 9));
            g.setColor(new Color(230, 240, 255, 70));
            g.fill(new Ellipse2D.Double(-5.2 * u * beat, -3.8 * u, 5.2 * u * beat, 2.2 * u));
            g.fill(new Ellipse2D.Double(0, -3.8 * u, 5.2 * u * beat, 2.2 * u));
            // тельце: тёмная грудка и светящееся брюшко
            g.setColor(new Color(40, 34, 24, 230));
            g.fill(new Ellipse2D.Double(-1.3 * u, -3.6 * u, 2.6 * u, 3.2 * u));
            g.setColor(new Color(255, 255, 200, (int) (120 + 135 * glow)));
            g.fill(new Ellipse2D.Double(-1.6 * u, -0.8 * u, 3.2 * u, 4.6 * u));
            g.setColor(new Color(255, 255, 255, (int) (60 + 150 * glow)));
            g.fill(new Ellipse2D.Double(-0.8 * u, 0.2 * u, 1.6 * u, 2.2 * u));
            g.setTransform(keep);
        }
    }

    private void drawParticles(Graphics2D g0) {
        for (int i = 0; i < PART_MAX; i++) {
            if (plife[i] <= 0) {
                continue;
            }
            double frac = Math.max(0, Math.min(1, plife[i] / pmax[i]));
            double fade = Math.min(1, frac * 3);           // исчезает в конце жизни
            double size = psize[i];
            int rgb = pcolor[i];
            if (ptype[i] == P_LEAF) {
                Graphics2D g = (Graphics2D) g0.create();
                g.translate(px[i], py[i]);
                g.rotate(prot[i]);
                double dim = dimF(0.7);
                Color c = shade(rgb, dim);
                g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), (int) (255 * fade)));
                g.fill(new Ellipse2D.Double(-size, -size * 0.5, size * 2, size));
                g.setColor(new Color(0, 0, 0, (int) (60 * fade)));
                g.setStroke(new BasicStroke(1f));
                g.draw(new Line2D.Double(-size, 0, size, 0));
                g.dispose();
            } else if (ptype[i] == P_SPARK) {
                double d = size * (0.4 + 0.6 * frac);
                g0.setColor(new Color((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, (int) (255 * fade)));
                g0.fill(new Ellipse2D.Double(px[i] - d, py[i] - d, d * 2, d * 2));
            } else if (ptype[i] == P_PUFF) {
                double d = size * (2.0 - 1.0 * frac);
                int a = (int) (95 * Math.min(1, frac * 2.2) * Math.min(1, (1 - frac) * 6 + 0.25));
                g0.setPaint(new RadialGradientPaint((float) px[i], (float) py[i], (float) d,
                        new float[]{0f, 0.6f, 1f},
                        new Color[]{new Color((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, a),
                                new Color((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, a / 2),
                                new Color((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, 0)}));
                g0.fill(new Ellipse2D.Double(px[i] - d, py[i] - d, d * 2, d * 2));
            } else if (ptype[i] == P_SPORE) {
                double d = size * (0.8 + 0.4 * frac);
                int a = (int) (230 * fade);
                g0.setPaint(new RadialGradientPaint((float) px[i], (float) py[i], (float) (d * 2.6),
                        new float[]{0f, 1f},
                        new Color[]{new Color((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, a / 3),
                                new Color((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, 0)}));
                g0.fill(new Ellipse2D.Double(px[i] - d * 2.6, py[i] - d * 2.6, d * 5.2, d * 5.2));
                g0.setColor(new Color((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, a));
                g0.fill(new Ellipse2D.Double(px[i] - d * 0.6, py[i] - d * 0.6, d * 1.2, d * 1.2));
            } else if (ptype[i] == P_SNOW) {
                g0.setColor(new Color(255, 255, 255, (int) (235 * fade)));
                g0.fill(new Ellipse2D.Double(px[i] - size / 2, py[i] - size / 2, size, size));
            } else {
                double d = size * (1.2 - 0.4 * frac);
                g0.setColor(new Color((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, (int) (200 * fade)));
                g0.fill(new Ellipse2D.Double(px[i] - d, py[i] - d, d * 2, d * 2));
            }
        }
    }
}
