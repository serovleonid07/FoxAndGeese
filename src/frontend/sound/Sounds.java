package frontend.sound;

import backend.bot.*;
import backend.core.*;
import backend.modes.*;
import frontend.achievements.*;
import frontend.effects.*;
import frontend.graphics.*;
import frontend.themes.*;
import frontend.ui.*;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.LineEvent;

// Короткие звуки событий. Файлы лежат в images/sounds/*.wav. Если нет звуковой карты или файла,
// молча ничего не делаем. Учитывает настройку «Звук».
public final class Sounds {
    private static final int MAX_PARALLEL = 6;
    private static final Map<String, byte[]> cache = new HashMap<>();
    private static final AtomicInteger active = new AtomicInteger();
    private static final ExecutorService pool = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "sounds");
        t.setDaemon(true);
        return t;
    });
    private static boolean broken = false;

    private Sounds() {
    }

    public static void play(String name) {
        if (broken || !Settings.isSound() || Settings.getMasterVolume() * Settings.getSfxVolume() < 20) {
            return;
        }
        pool.execute(() -> playNow(name));
    }

    private static void playNow(String name) {
        if (active.get() >= MAX_PARALLEL) {
            return;
        }
        try {
            byte[] data = load(name);
            if (data == null) {
                return;
            }
            AudioInputStream in = AudioSystem.getAudioInputStream(new ByteArrayInputStream(data));
            Clip clip = AudioSystem.getClip();
            active.incrementAndGet();
            clip.addLineListener(e -> {
                if (e.getType() == LineEvent.Type.STOP) {
                    clip.close();
                    active.decrementAndGet();
                }
            });
            clip.open(in);
            double level = Settings.getMasterVolume() / 100.0 * Settings.getSfxVolume() / 100.0;
            if (clip.isControlSupported(javax.sound.sampled.FloatControl.Type.MASTER_GAIN)) {
                javax.sound.sampled.FloatControl gain =
                        (javax.sound.sampled.FloatControl) clip.getControl(javax.sound.sampled.FloatControl.Type.MASTER_GAIN);
                double db = 20 * Math.log10(Math.max(0.001, level));
                gain.setValue((float) Math.max(gain.getMinimum(), Math.min(gain.getMaximum(), db)));
            }
            clip.start();
        } catch (Throwable e) {
            broken = true;   // нет аудиоустройства: больше не пробуем
        }
    }

    static byte[] bytes(String name) {
        return load(name);
    }

    private static byte[] load(String name) {
        synchronized (cache) {
            if (cache.containsKey(name)) {
                return cache.get(name);
            }
        }
        byte[] data = null;
        try (InputStream s = PieceImages.openStream("sounds/" + name + ".wav")) {
            if (s != null) {
                data = new BufferedInputStream(s).readAllBytes();
            }
        } catch (Exception e) {
            data = null;
        }
        synchronized (cache) {
            cache.put(name, data);
        }
        return data;
    }
}
