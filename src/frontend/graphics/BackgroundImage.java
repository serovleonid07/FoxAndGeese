package frontend.graphics;

import backend.bot.*;
import backend.core.*;
import backend.modes.*;
import frontend.achievements.*;
import frontend.effects.*;
import frontend.sound.*;
import frontend.themes.*;
import frontend.ui.*;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

// Фоновая картинка (луг, забор, деревья). Широкая (16:9), растягивается по высоте или ширине окна так, чтобы закрыть его.
// Есть три темы: день, вечер, зима (у каждой свой файл). Выбранная тема хранится в Settings.
// Если файла нет, метод get возвращает null, и поле рисуется на обычном однотонном фоне.
public class BackgroundImage {
    private static final String[] FILES = {"background.png", "background_evening.png", "background_winter.png", "background.png", "background_rain.png"};

    private BufferedImage original = null;   // исходная картинка выбранной темы
    private int loadedTheme = -1;            // для какой темы она загружена
    private BufferedImage scaled = null;     // картинка нужного размера (кэш)
    private int scaledW = -1;                // для какого размера сделан кэш
    private int scaledH = -1;
    private BufferedImage eveningOrig = null;   // вечерняя картинка для темы «Смена суток»
    private BufferedImage dayScaled = null;
    private BufferedImage eveningScaled = null;
    private int blendStep = -1;              // для какой стадии суток собран кадр

    // Следит, чтобы загруженная картинка соответствовала выбранной теме.
    private void checkTheme() {
        int theme = Settings.getTheme();
        if (theme != loadedTheme) {
            loadedTheme = theme;
            original = PieceImages.load(FILES[theme]);
            if (original == null) {
                original = PieceImages.load(FILES[0]);   // нет файла темы: берём дневной
            }
            eveningOrig = theme == Settings.THEME_CYCLE ? PieceImages.load(FILES[Settings.THEME_EVENING]) : null;
            scaled = null;
            scaledW = -1;
            scaledH = -1;
            dayScaled = null;
            eveningScaled = null;
            blendStep = -1;
        }
    }

    // Есть ли картинка (удалось ли её загрузить).
    public boolean isLoaded() {
        checkTheme();
        return original != null;
    }

    // Исходная картинка выбранной темы без изменения размера (или null). Нужна эффектам тем.
    public BufferedImage getOriginal() {
        checkTheme();
        return original;
    }

    // Возвращает фон для окна w x h: картинка растянута так, чтобы закрыть окно целиком (лишнее обрезается
    // по краям, пропорции сохраняются). Рисовать её нужно по центру окна. Если картинки нет, вернёт null.
    public BufferedImage get(int w, int h) {
        checkTheme();
        if (original == null || w <= 0 || h <= 0) {
            return null;
        }
        double sc = Math.max((double) w / original.getWidth(), (double) h / original.getHeight());
        int iw = (int) Math.ceil(original.getWidth() * sc);
        int ih = (int) Math.ceil(original.getHeight() * sc);
        if (loadedTheme == Settings.THEME_CYCLE && eveningOrig != null) {
            return blended(iw, ih);
        }
        if (iw != scaledW || ih != scaledH || scaled == null) {
            scaled = scale(original, iw, ih);
            scaledW = iw;
            scaledH = ih;
        }
        return scaled;
    }

    private static BufferedImage scale(BufferedImage src, int iw, int ih) {
        BufferedImage out = new BufferedImage(iw, ih, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(src, 0, 0, iw, ih, null);
        g.dispose();
        return out;
    }

    // Тема «Смена суток»: плавно перетекает дневной фон в вечерний. Кадр пересобираем,
    // только когда стадия суток заметно изменилась (48 ступеней).
    private BufferedImage blended(int iw, int ih) {
        if (iw != scaledW || ih != scaledH || dayScaled == null) {
            dayScaled = scale(original, iw, ih);
            eveningScaled = scale(eveningOrig, iw, ih);
            scaledW = iw;
            scaledH = ih;
            scaled = new BufferedImage(iw, ih, BufferedImage.TYPE_INT_RGB);
            blendStep = -1;
        }
        double n = DayCycle.night();
        double mix = Math.max(0, Math.min(1, (n - 0.2) / 0.6));   // день до 0.2, вечер после 0.8
        int step = (int) Math.round(mix * 48);
        if (step != blendStep) {
            blendStep = step;
            Graphics2D g = scaled.createGraphics();
            g.drawImage(dayScaled, 0, 0, null);
            if (step > 0) {
                g.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, step / 48f));
                g.drawImage(eveningScaled, 0, 0, null);
            }
            g.dispose();
        }
        return scaled;
    }
}
