package frontend.themes;

import backend.bot.*;
import backend.core.*;
import backend.modes.*;
import frontend.achievements.*;
import frontend.effects.*;
import frontend.graphics.*;
import frontend.sound.*;
import frontend.ui.*;

// Часы темы «Смена суток»: один полный круг (утро, день, закат, ночь) за PERIOD_MS.
// Общие для меню и игрового поля, чтобы обе панели показывали одно и то же время.
public final class DayCycle {
    static final long PERIOD_MS = 180_000;
    private static final long START = System.currentTimeMillis();
    private static final double START_ANGLE = -1.3;    // игра начинается утром

    private DayCycle() {
    }

    // Угол круга: 0 — полдень, ±π/2 — солнце на горизонте, π — полночь.
    static Double fixedAngle = null;      // для проверок: заморозить время суток

    static double angle() {
        if (fixedAngle != null) {
            return fixedAngle;
        }
        double t = ((System.currentTimeMillis() - START) % PERIOD_MS) / (double) PERIOD_MS;
        return START_ANGLE + 2 * Math.PI * t;
    }

    private static final int PHASE_OFFSET = new java.util.Random().nextInt(8);

    // Фаза луны в «Смене суток»: полный цикл из 8 фаз, по одной на каждые сутки (меняется в полдень,
    // так что всю ночь луна одной фазы). 0 новолуние, 1-3 растущая, 4 полнолуние, 5-7 старая.
    public static int moonPhase() {
        return Math.floorMod((int) Math.floor(angle() / (2 * Math.PI)) + PHASE_OFFSET, 8);
    }

    // Высота солнца над горизонтом: 1 в полдень, 0 на горизонте, -1 в полночь.
    public static double sunElevation() {
        return Math.cos(angle());
    }

    // Насколько «ночь»: 0 — день, 1 — глубокая ночь.
    public static double night() {
        return (1 - Math.cos(angle())) / 2;
    }

    // Горизонтальное положение солнца в координатах фона (0..1778).
    public static double sunX() {
        return ThemeEffects.BG_W / 2.0 + 560 * Math.sin(angle());
    }

    // Луна ходит по той же дуге, но с противоположной стороны.
    public static double moonX() {
        return ThemeEffects.BG_W / 2.0 - 560 * Math.sin(angle());
    }
}
