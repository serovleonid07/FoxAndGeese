package frontend.sound;

import backend.bot.*;
import backend.core.*;
import backend.modes.*;
import frontend.achievements.*;
import frontend.effects.*;
import frontend.graphics.*;
import frontend.themes.*;
import frontend.ui.*;

import java.io.ByteArrayInputStream;
import java.util.HashMap;
import java.util.Map;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.FloatControl;

// Фоновые звуки темы (птицы, сверчки, ветер, дождь). Петли играют тихо и плавно сменяют друг друга.
// ThemeEffects каждый кадр говорит, какие петли нужны и с какой громкостью (0..1);
// отдельный поток плавно подводит громкость. Если вызовов нет больше секунды (окно скрыто), всё затихает.
public final class Ambient {
    private static final double MAX_DB_RANGE = 34;   // громкость 0 соответствует -34 дБ и тише
    private static final double LOUDEST_DB = -9;      // самый громкий фон: заметный, но не мешает звукам событий

    private static final Map<String, Double> target = new HashMap<>();
    private static final Map<String, Double> current = new HashMap<>();
    private static final Map<String, Clip> clips = new HashMap<>();
    private static long lastCall = 0;
    private static Thread worker = null;
    private static boolean broken = false;

    private Ambient() {
    }

    // Нужные петли на этот кадр: names[i] с громкостью volumes[i]. Остальные затихают.
    public static synchronized void want(String[] names, double[] volumes) {
        if (broken) {
            return;
        }
        lastCall = System.currentTimeMillis();
        for (String n : target.keySet()) {
            target.put(n, 0.0);
        }
        for (int i = 0; i < names.length; i++) {
            target.put(names[i], volumes[i]);
        }
        if (worker == null) {
            worker = new Thread(Ambient::loop, "ambient");
            worker.setDaemon(true);
            worker.start();
        }
    }

    private static void loop() {
        long prev = System.currentTimeMillis();
        while (!broken) {
            try {
                Thread.sleep(80);
            } catch (InterruptedException e) {
                return;
            }
            long now = System.currentTimeMillis();
            double dt = (now - prev) / 1000.0;
            prev = now;
            try {
                step(dt, now);
            } catch (Throwable e) {
                broken = true;
            }
        }
    }

    private static synchronized void step(double dt, long now) throws Exception {
        boolean silent = !Settings.isSound() || !Settings.isEffects() || now - lastCall > 1200;
        for (Map.Entry<String, Double> e : target.entrySet()) {
            String name = e.getKey();
            double goal = silent ? 0 : e.getValue();
            double cur = current.getOrDefault(name, 0.0);
            double speed = 0.5 * dt;                  // смена фона занимает пару секунд
            cur = cur < goal ? Math.min(goal, cur + speed) : Math.max(goal, cur - speed);
            current.put(name, cur);
            Clip clip = clips.get(name);
            if (cur <= 0.001) {
                if (clip != null && clip.isRunning()) {
                    clip.stop();
                }
                continue;
            }
            if (clip == null) {
                byte[] data = Sounds.bytes(name);
                if (data == null) {
                    target.put(name, 0.0);
                    continue;
                }
                clip = AudioSystem.getClip();
                clip.open(AudioSystem.getAudioInputStream(new ByteArrayInputStream(data)));
                clips.put(name, clip);
            }
            if (clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                FloatControl gain = (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN);
                double level = cur * Settings.getMasterVolume() / 100.0 * Settings.getAmbientVolume() / 100.0;
                if (level < 0.005) {
                    clip.stop();
                    continue;
                }
                double db = LOUDEST_DB - MAX_DB_RANGE * (1 - level);
                gain.setValue((float) Math.max(gain.getMinimum(), Math.min(gain.getMaximum(), db)));
            }
            if (!clip.isRunning()) {
                clip.loop(Clip.LOOP_CONTINUOUSLY);
            }
        }
    }
}
