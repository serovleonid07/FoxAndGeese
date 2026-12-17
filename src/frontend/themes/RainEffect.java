package frontend.themes;

import backend.bot.*;
import backend.core.*;
import backend.modes.*;
import frontend.achievements.*;
import frontend.effects.*;
import frontend.graphics.*;
import frontend.sound.*;
import frontend.ui.*;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.util.Random;

// Эффекты темы «Дождь»: капли на разных глубинах, круги на земле и лужах, зонтик у курсора,
// тучи и молния (щелчок по небу), брызги по лужам (щелчок по луже).
// Координаты фона 0..1000, как в ThemeEffects; панель передаёт сюда своё положение через setView.
public final class RainEffect {
    private static final int DROPS = 300;
    private static final int RIPPLES = 120;
    private static final int SPLASH = 200;
    private static final double[][] CROWNS = {{155, 305, 160, 135}, {850 + ThemeEffects.RIGHT, 295, 140, 115}};
    // Лужи: x, y, полуширина, полувысота (координаты фона).
    private static final double[][] PUDDLES = {{250, 780, 70, 16}, {330, 905, 85, 18}, {760 + ThemeEffects.RIGHT, 770, 75, 17},
            {1450, 925, 80, 18}, {930 + ThemeEffects.RIGHT, 760, 45, 11}, {60, 930, 50, 12}, {120, 700, 40, 10},
            {1350, 780, 55, 13}};
    private static final double HORIZON = 425;      // граница неба (за ней забор и деревья)
    private static final double CLOUD_BOTTOM = 330; // по этой высоте щёлкаем по тучам

    private final Random rnd = new Random();
    private int w, h, ox, oy;
    private double s = 1, ui = 1;

    // Капли: положение, глубина (0 далеко, 1 близко), высота земли, на которую упадёт.
    private final double[] dx = new double[DROPS], dy = new double[DROPS], dz = new double[DROPS], dg = new double[DROPS];
    // Круги на воде.
    private final double[] rx = new double[RIPPLES], ry = new double[RIPPLES], rAge = new double[RIPPLES],
            rMax = new double[RIPPLES], rPow = new double[RIPPLES];
    private final boolean[] rOn = new boolean[RIPPLES];
    // Брызги.
    private final double[] sx = new double[SPLASH], sy = new double[SPLASH], svx = new double[SPLASH],
            svy = new double[SPLASH], sLife = new double[SPLASH];

    private double time = 0;
    private double wind = 0;
    private boolean ready = false;

    // Молния.
    private long boltAt = 0;
    private double[] boltX = new double[0], boltY = new double[0];
    private double[][] branches = new double[0][];
    private long flashAt = 0;
    private double nextAuto = 20;
    private long thunderAt = 0;

    // Зонтик.
    private double umbrellaDry = 0;      // сколько секунд назад капля попала в зонтик
    private double dryAcc = 0;

    public void setView(int w, int h, int ox, int oy, double s, double ui) {
        this.w = w;
        this.h = h;
        this.ox = ox;
        this.oy = oy;
        this.s = s;
        this.ui = ui;
    }

    public void reset() {
        ready = false;
        for (int i = 0; i < RIPPLES; i++) {
            rOn[i] = false;
        }
        for (int i = 0; i < SPLASH; i++) {
            sLife[i] = 0;
        }
        boltAt = 0;
        flashAt = 0;
    }

    private double scrX(double bx) {
        return ox + bx * s;
    }

    private double scrY(double by) {
        return oy + by * s;
    }

    private double groundFor(double z) {
        // Дальние капли падают на дальнюю (верхнюю) часть луга, ближние на нижнюю.
        return scrY(575 + z * 380 + rnd.nextDouble() * 40);
    }

    private void respawn(int i, boolean anywhere) {
        dz[i] = Math.pow(rnd.nextDouble(), 0.9);
        dx[i] = rnd.nextDouble() * (w + 200) - 100;
        dy[i] = anywhere ? rnd.nextDouble() * h : -rnd.nextDouble() * 120 - 20;
        dg[i] = groundFor(dz[i]);
        if (anywhere && dy[i] > dg[i]) {
            dy[i] = dg[i] - rnd.nextDouble() * 200;
        }
    }

    private double speed(double z) {
        return (520 + 1000 * z) * Math.max(0.8, ui);
    }

    public void update(double dt, boolean hasMouse, double mx, double my, long lastMoveMs) {
        if (w <= 0) {
            return;
        }
        if (!ready) {
            ready = true;
            for (int i = 0; i < DROPS; i++) {
                respawn(i, true);
            }
        }
        time += dt;
        wind = 0.2 * Math.sin(time * 0.23) + 0.1 * Math.sin(time * 0.71 + 1);
        double umbR = 62 * ui;
        boolean dryNow = false;
        for (int i = 0; i < DROPS; i++) {
            double sp = speed(dz[i]);
            dx[i] += sp * wind * dt;
            dy[i] += sp * dt;
            if (hasMouse && dz[i] > 0.25 && dy[i] < my + 4 && dy[i] > my - umbR) {
                double ddx = dx[i] - mx;
                double ddy = dy[i] - (my - umbR * 0.1);
                if (ddx * ddx + ddy * ddy < umbR * umbR && dy[i] < my - umbR * 0.15 + Math.abs(ddx) * 0.15) {
                    dryNow = true;
                    for (int n = 0; n < 2; n++) {
                        addSplash(dx[i], dy[i], (ddx > 0 ? 1 : -1) * (40 + rnd.nextDouble() * 90),
                                -30 - rnd.nextDouble() * 60);
                    }
                    respawn(i, false);
                    continue;
                }
            }
            if (dy[i] >= dg[i]) {
                land(i);
                respawn(i, false);
            }
        }
        // Дни без дождя на зонтике не считаем: нужно, чтобы курсор двигали и капли попадали.
        if (dryNow && System.currentTimeMillis() - lastMoveMs < 4000) {
            umbrellaDry = 0.6;
        } else {
            umbrellaDry = Math.max(0, umbrellaDry - dt);
        }
        if (umbrellaDry > 0) {
            dryAcc += dt;
            if (dryAcc >= 1) {
                dryAcc -= 1;
                Achievements.add("umbrella_sec", 1);
            }
        }
        for (int i = 0; i < RIPPLES; i++) {
            if (rOn[i]) {
                rAge[i] += dt;
                if (rAge[i] > 0.9) {
                    rOn[i] = false;
                }
            }
        }
        for (int i = 0; i < SPLASH; i++) {
            if (sLife[i] > 0) {
                sLife[i] -= dt;
                svy[i] += 520 * dt;
                sx[i] += svx[i] * dt;
                sy[i] += svy[i] * dt;
            }
        }
        long now = System.currentTimeMillis();
        if (thunderAt != 0 && now >= thunderAt) {
            thunderAt = 0;
            Sounds.play("thunder");
        }
        nextAuto -= dt;
        if (nextAuto <= 0) {
            nextAuto = 30 + rnd.nextDouble() * 40;
            flashAt = now;             // далёкая гроза: только вспышка и тихий гром
            thunderAt = now + 900 + (long) (rnd.nextDouble() * 1200);
        }
    }

    private void land(int i) {
        if (dz[i] > 0.3) {
            addRipple(dx[i], dg[i], (6 + 22 * dz[i]) * ui, 0.25 + 0.5 * dz[i]);
        }
        if (dz[i] > 0.75) {
            addSplash(dx[i], dg[i], (rnd.nextDouble() - 0.5) * 60, -70 - rnd.nextDouble() * 60);
        }
    }

    private void addRipple(double x, double y, double max, double pow) {
        for (int i = 0; i < RIPPLES; i++) {
            if (!rOn[i]) {
                rOn[i] = true;
                rx[i] = x;
                ry[i] = y;
                rAge[i] = 0;
                rMax[i] = max;
                rPow[i] = pow;
                return;
            }
        }
    }

    private void addSplash(double x, double y, double vx, double vy) {
        for (int i = 0; i < SPLASH; i++) {
            if (sLife[i] <= 0) {
                sx[i] = x;
                sy[i] = y;
                svx[i] = vx;
                svy[i] = vy;
                sLife[i] = 0.35 + rnd.nextDouble() * 0.25;
                return;
            }
        }
    }

    // ---------- Взаимодействие ----------

    private boolean inCrown(double bx, double by) {
        for (double[] c : CROWNS) {
            double ex = (bx - c[0]) / (c[2] * 1.1);
            double ey = (by - c[1]) / (c[3] * 1.1);
            if (ex * ex + ey * ey < 1) {
                return true;
            }
        }
        return false;
    }

    private int puddleAt(double bx, double by) {
        for (int i = 0; i < PUDDLES.length; i++) {
            double ex = (bx - PUDDLES[i][0]) / (PUDDLES[i][2] * 1.1);
            double ey = (by - PUDDLES[i][1]) / (PUDDLES[i][3] * 1.8);
            if (ex * ex + ey * ey < 1) {
                return i;
            }
        }
        return -1;
    }

    // Есть ли что-то интерактивное в точке экрана; при act — делаем действие.
    public boolean probe(int x, int y, boolean act) {
        double bx = (x - ox) / s;
        double by = (y - oy) / s;
        int p = puddleAt(bx, by);
        if (p >= 0) {
            if (act) {
                splashPuddle(p);
            }
            return true;
        }
        if (by < CLOUD_BOTTOM && !inCrown(bx, by)) {
            if (act) {
                strike(x, y);
            }
            return true;
        }
        return false;
    }

    private void splashPuddle(int p) {
        double cx = scrX(PUDDLES[p][0]);
        double cy = scrY(PUDDLES[p][1]);
        double pw = PUDDLES[p][2] * s;
        Achievements.add("puddles", 1);
        Sounds.play("splash");
        for (int k = 0; k < 3; k++) {
            addRipple(cx, cy, pw * (0.5 + 0.3 * k), 0.9);
        }
        for (int n = 0; n < 22; n++) {
            addSplash(cx + (rnd.nextDouble() - 0.5) * pw, cy, (rnd.nextDouble() - 0.5) * 220,
                    -220 - rnd.nextDouble() * 260);
        }
    }

    // Молния из точки (x, y) вниз до горизонта.
    private void strike(double x, double y) {
        Achievements.add("thunder", 1);
        long now = System.currentTimeMillis();
        boltAt = now;
        flashAt = now;
        double endY = scrY(HORIZON);
        int steps = Math.max(6, (int) ((endY - y) / (22 * ui)));
        boltX = new double[steps + 1];
        boltY = new double[steps + 1];
        double cx = x;
        for (int i = 0; i <= steps; i++) {
            boltX[i] = cx;
            boltY[i] = y + (endY - y) * i / steps;
            cx += (rnd.nextDouble() - 0.5) * 36 * ui;
        }
        branches = new double[3][];
        for (int b = 0; b < 3; b++) {
            int from = 1 + rnd.nextInt(Math.max(1, steps - 1));
            double dir = rnd.nextBoolean() ? 1 : -1;
            double[] br = new double[8];
            double bxp = boltX[from];
            double byp = boltY[from];
            for (int k = 0; k < 4; k++) {
                bxp += dir * (10 + rnd.nextDouble() * 22) * ui;
                byp += (8 + rnd.nextDouble() * 16) * ui;
                br[k * 2] = bxp;
                br[k * 2 + 1] = byp;
            }
            branches[b] = new double[]{boltX[from], boltY[from], br[0], br[1], br[2], br[3], br[4], br[5], br[6], br[7]};
        }
        thunderAt = now + 350 + (long) (rnd.nextDouble() * 500);
        for (int n = 0; n < 3; n++) {
            addRipple(boltX[steps], endY, (20 + 14 * n) * ui, 0.8);
        }
    }

    // ---------- Рисование ----------

    // Под игровым полем: тучи, лужи, круги на воде, дальние капли.
    public void paintBack(Graphics2D g0) {
        if (w <= 0 || !ready) {
            return;
        }
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
        drawClouds(g);
        drawPuddles(g);
        drawRipples(g);
        drawDrops(g, 0, 0.4);
        g.dispose();
    }

    // Поверх всего: ближние капли, брызги, зонтик, молния и вспышка.
    public void paintFront(Graphics2D g0, boolean hasMouse, double mx, double my) {
        if (w <= 0 || !ready) {
            return;
        }
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
        drawDrops(g, 0.4, 1.01);
        g.setStroke(new BasicStroke((float) (1.4 * ui), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        for (int i = 0; i < SPLASH; i++) {
            if (sLife[i] > 0) {
                g.setColor(new Color(215, 235, 255, (int) (200 * Math.min(1, sLife[i] * 3))));
                g.draw(new Line2D.Double(sx[i], sy[i], sx[i] - svx[i] * 0.02, sy[i] - svy[i] * 0.02));
            }
        }
        if (hasMouse) {
            drawUmbrella(g, mx, my);
        }
        drawLightning(g);
        g.dispose();
    }

    private void drawClouds(Graphics2D g) {
        long now = System.currentTimeMillis();
        double flash = flashLevel(now);
        int base = (int) (92 + 90 * flash);
        for (int i = 0; i < 14; i++) {
            double bxp = ((i * 211 + time * (4 + (i % 3) * 2)) % (ThemeEffects.BG_W + 300)) - 150;
            double byp = 150 + (i % 4) * 36;
            double rxp = (130 + (i * 41) % 80) * s;
            double ryp = (42 + (i * 17) % 22) * s;
            float cx = (float) scrX(bxp);
            float cy = (float) scrY(byp);
            g.setPaint(new RadialGradientPaint(cx, cy, (float) rxp, new float[]{0f, 0.6f, 1f},
                    new Color[]{new Color(base, base + 6, base + 20, 150), new Color(base, base + 6, base + 20, 70),
                            new Color(base, base + 6, base + 20, 0)}));
            g.fill(new Ellipse2D.Double(cx - rxp, cy - ryp * 1.4, rxp * 2, ryp * 2.8));
        }
    }

    private void drawPuddles(Graphics2D g) {
        for (double[] p : PUDDLES) {
            double cx = scrX(p[0]);
            double cy = scrY(p[1]);
            double pw = p[2] * s;
            double ph = p[3] * s;
            g.setPaint(new RadialGradientPaint((float) cx, (float) cy, (float) pw, new float[]{0f, 0.8f, 1f},
                    new Color[]{new Color(120, 150, 185, 130), new Color(100, 130, 165, 110), new Color(90, 120, 150, 0)},
                    java.awt.MultipleGradientPaint.CycleMethod.NO_CYCLE));
            java.awt.geom.AffineTransform old = g.getTransform();
            g.translate(cx, cy);
            g.scale(1, ph / pw);
            g.fill(new Ellipse2D.Double(-pw, -pw, pw * 2, pw * 2));
            g.setTransform(old);
            g.setColor(new Color(235, 245, 255, 70));
            g.fill(new Ellipse2D.Double(cx - pw * 0.45, cy - ph * 0.45, pw * 0.5, ph * 0.3));
        }
    }

    private void drawRipples(Graphics2D g) {
        for (int i = 0; i < RIPPLES; i++) {
            if (!rOn[i]) {
                continue;
            }
            double t = rAge[i] / 0.9;
            double r = rMax[i] * (0.2 + 0.8 * t);
            int a = (int) (170 * rPow[i] * (1 - t));
            if (a <= 0) {
                continue;
            }
            g.setStroke(new BasicStroke((float) Math.max(0.8, 1.4 * ui * (1 - t))));
            g.setColor(new Color(225, 240, 255, Math.min(255, a)));
            g.draw(new Ellipse2D.Double(rx[i] - r, ry[i] - r * 0.32, r * 2, r * 0.64));
        }
    }

    // Капли с глубиной от lo до hi: далёкие короткие и бледные, близкие длинные, самые близкие размытые.
    private void drawDrops(Graphics2D g, double lo, double hi) {
        for (int i = 0; i < DROPS; i++) {
            double z = dz[i];
            if (z < lo || z >= hi) {
                continue;
            }
            double len = (7 + 30 * z) * ui;
            double vx = wind;
            double norm = Math.sqrt(1 + vx * vx);
            double tx = dx[i] - vx / norm * len;
            double ty = dy[i] - 1 / norm * len;
            if (z > 0.88) {
                g.setStroke(new BasicStroke((float) (3.4 * ui), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.setColor(new Color(225, 238, 255, 55));
                g.draw(new Line2D.Double(dx[i], dy[i], dx[i] - vx / norm * len * 1.5, dy[i] - len * 1.5));
                continue;
            }
            g.setStroke(new BasicStroke((float) ((0.7 + 1.5 * z) * ui), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(new Color(205, 225, 250, (int) (60 + 140 * z)));
            g.draw(new Line2D.Double(dx[i], dy[i], tx, ty));
        }
    }

    // Зонтик у курсора: красно-белый купол над указателем.
    private void drawUmbrella(Graphics2D g0, double mx, double my) {
        Graphics2D g = (Graphics2D) g0.create();
        double r = 62 * ui * 0.62;
        double top = my - r * 1.7;
        double cy = my - r * 0.95;
        g.setStroke(new BasicStroke((float) (2 * ui), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(60, 50, 50, 190));
        g.draw(new Line2D.Double(mx, cy, mx, my - 3 * ui));
        int segs = 6;
        for (int k = 0; k < segs; k++) {
            double a0 = Math.PI + Math.PI * k / segs;
            double a1 = Math.PI + Math.PI * (k + 1) / segs;
            Path2D.Double seg = new Path2D.Double();
            seg.moveTo(mx, top + 2 * ui);
            for (int j = 0; j <= 6; j++) {
                double a = a0 + (a1 - a0) * j / 6;
                seg.lineTo(mx + Math.cos(a) * r * 1.75, cy + Math.sin(a) * (cy - top) * 0.98);
            }
            seg.closePath();
            g.setColor(k % 2 == 0 ? new Color(214, 58, 58, 215) : new Color(248, 244, 236, 215));
            g.fill(seg);
        }
        g.setColor(new Color(110, 30, 30, 200));
        g.draw(new java.awt.geom.Arc2D.Double(mx - r * 1.75, top, r * 3.5, (cy - top) * 2, 0, 180, java.awt.geom.Arc2D.OPEN));
        g.dispose();
    }

    private double flashLevel(long now) {
        if (flashAt == 0) {
            return 0;
        }
        double t = (now - flashAt) / 1000.0;
        if (t > 1.1) {
            return 0;
        }
        // Двойная вспышка: быстрый пик, спад, второй пик.
        double a = Math.exp(-t * 7);
        double b = t > 0.18 ? 0.7 * Math.exp(-(t - 0.18) * 6) : 0;
        return Math.min(1, a + b);
    }

    private void drawLightning(Graphics2D g) {
        long now = System.currentTimeMillis();
        double flash = flashLevel(now);
        if (flash > 0.01) {
            g.setColor(new Color(225, 235, 255, (int) (120 * flash)));
            g.fillRect(0, 0, w, h);
        }
        double bt = (now - boltAt) / 1000.0;
        if (boltAt != 0 && bt < 0.45 && boltX.length > 1) {
            double a = Math.max(0, 1 - bt / 0.45);
            g.setStroke(new BasicStroke((float) (7 * ui), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(new Color(190, 210, 255, (int) (70 * a)));
            drawBolt(g);
            g.setStroke(new BasicStroke((float) (2.4 * ui), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(new Color(255, 255, 255, (int) (255 * a)));
            drawBolt(g);
        }
    }

    private void drawBolt(Graphics2D g) {
        Path2D.Double path = new Path2D.Double();
        path.moveTo(boltX[0], boltY[0]);
        for (int i = 1; i < boltX.length; i++) {
            path.lineTo(boltX[i], boltY[i]);
        }
        g.draw(path);
        for (double[] br : branches) {
            Path2D.Double bp = new Path2D.Double();
            bp.moveTo(br[0], br[1]);
            for (int k = 2; k < br.length; k += 2) {
                bp.lineTo(br[k], br[k + 1]);
            }
            g.draw(bp);
        }
    }
}
