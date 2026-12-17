package frontend.effects;

import frontend.graphics.*;
import frontend.ui.*;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.CubicCurve2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

// Бегущие по фону зверьки: лиса, гусь, несколько гусей или целая стая. Координаты фона (ширина BG_W, высота 1000).
// Фигурки рисуем кодом, а не картинкой: у них двигаются ноги, хвост, голова и крылья, поэтому они выглядят живыми.
public class Runners {
    private static final double SIZE = 84;     // высота фигурки в координатах фона
    private final Random rnd = new Random();
    private final List<Runner> runners = new ArrayList<>();
    private double wait = 6 + Math.random() * 8;

    private static class Runner {
        boolean fox;
        double x, y, vx, phase, size, bob;
        double hop = 0;          // секунды прыжка после щелчка (0 — не прыгает)
        boolean scared = false;
        boolean flock = false;   // бежит в стае
    }

    public void update(double dt) {
        for (int i = runners.size() - 1; i >= 0; i--) {
            Runner r = runners.get(i);
            if (r.hop > 0) {
                r.hop = Math.max(0, r.hop - dt);
            }
            r.x += r.vx * dt;
            r.phase += dt * Math.abs(r.vx) / 20.0 * (r.fox ? 1.1 : 1.0);
            if (r.vx > 0 ? r.x > ThemeEffects.BG_W + 140 : r.x < -140) {
                runners.remove(i);
            }
        }
        if (runners.isEmpty()) {
            wait -= dt;
            if (wait <= 0) {
                spawn();
                wait = 14 + rnd.nextDouble() * 26;
            }
        }
    }

    void spawn() {
        boolean right = rnd.nextBoolean();
        int kind = rnd.nextInt(6);          // 0 лиса, 1 гусь, 2 два-три гуся, 3 стая, 4 лиса за гусем, 5 гусь
        double base = 840 + rnd.nextDouble() * 90;
        double speed = 150 + rnd.nextDouble() * 80;
        double dir = right ? 1 : -1;
        double startX = right ? -110 : ThemeEffects.BG_W + 110;
        int n;
        switch (kind) {
            case 0: n = 1; break;
            case 2: n = 2 + rnd.nextInt(2); break;
            case 3: n = 5 + rnd.nextInt(3); break;
            case 4: n = 2; break;
            default: n = 1;
        }
        for (int i = 0; i < n; i++) {
            Runner r = new Runner();
            r.flock = kind == 3;
            r.fox = kind == 0 || (kind == 4 && i == 1);
            r.size = SIZE * (kind == 3 ? 0.85 + rnd.nextDouble() * 0.2 : 1);
            double spread = kind == 3 ? 80 : 100;
            r.x = startX - dir * i * spread * (0.8 + rnd.nextDouble() * 0.4) - (kind == 4 && i == 1 ? 130 * dir : 0);
            r.y = base + (kind == 3 ? (rnd.nextDouble() - 0.5) * 70 : (i % 2) * 18);
            r.vx = dir * (speed * (0.92 + rnd.nextDouble() * 0.16) + (r.fox ? 25 : 0));
            r.phase = rnd.nextDouble() * 6;
            runners.add(r);
        }
    }

    // Результат щелчка по бегуну.
    public static class Poke {
        public boolean fox, flock;
        public double x, y;      // где сейчас бегун (координаты фона)
        public int count;        // сколько зверей подпрыгнуло
    }

    private Runner at(double bx, double by) {
        for (int i = runners.size() - 1; i >= 0; i--) {
            Runner r = runners.get(i);
            if (Math.abs(bx - r.x) < r.size * 0.55 && by > r.y - r.size * 0.5 - 6 && by < r.y + r.size * 0.5) {
                return r;
            }
        }
        return null;
    }

    public boolean hit(double bx, double by) {
        return at(bx, by) != null;
    }

    // Щелчок: зверь подпрыгивает и ускоряется (стая пугается целиком). null — не попали.
    public Poke poke(double bx, double by) {
        Runner r = at(bx, by);
        if (r == null) {
            return null;
        }
        Poke p = new Poke();
        p.fox = r.fox;
        p.flock = r.flock;
        p.x = r.x;
        p.y = r.y;
        for (Runner o : runners) {
            if (o == r || (r.flock && o.flock)) {
                o.hop = 0.55 + rnd.nextDouble() * 0.15;
                if (!o.scared) {
                    o.scared = true;
                    o.vx *= 1.45;
                }
                p.count++;
            }
        }
        return p;
    }

    // ---------- Рисование ----------

    // Цвета по наряду.
    private static class Look {
        Color body, dark, light, wing, hat, coat;
        boolean wreath, stars;
    }

    private static Look look(Skins.Skin skin, boolean fox) {
        Look l = new Look();
        String id = skin == null ? "" : skin.id;
        if (fox) {
            l.body = new Color(0xD9661C);
            l.light = new Color(0xFFF1DC);
            l.dark = new Color(0x4A2410);
            if (id.startsWith("starry")) { l.body = new Color(0x4A58A8); l.light = new Color(0xC8D2F8); l.dark = new Color(0x1E2250); l.stars = true; }
            if (id.startsWith("sunset")) { l.body = new Color(0xE58A4E); l.light = new Color(0xFFD9C0); l.dark = new Color(0x5C3050); }
            if (id.startsWith("silver")) { l.body = new Color(0x8E939C); l.light = new Color(0xE2E5EA); l.dark = new Color(0x2C2F36); }
            if (id.startsWith("golden")) { l.body = new Color(0xE6B72E); l.light = new Color(0xFFEEA8); l.dark = new Color(0x6E4C10); l.stars = true; }
            if (id.startsWith("crystal")) { l.body = new Color(0x8FD3E6); l.light = new Color(0xEAFBFF); l.dark = new Color(0x3C6C80); l.stars = true; }
            l.wing = l.body;
        } else {
            l.body = new Color(0xF4F4F0);
            l.wing = new Color(0xDADAD2);
            l.dark = new Color(0x8A8A86);
            l.light = Color.WHITE;
            if (id.startsWith("starry")) { l.body = new Color(0xA9B4F0); l.wing = new Color(0x8795DC); l.stars = true; }
            if (id.startsWith("sunset")) { l.body = new Color(0xF6CBA4); l.wing = new Color(0xE3A5B5); }
            if (id.startsWith("brown")) { l.body = new Color(0x8A6444); l.wing = new Color(0x6B4A2F); }
            if (id.startsWith("white")) { l.body = Color.WHITE; l.wing = new Color(0xEDEDED); }
            if (id.startsWith("black")) { l.body = new Color(0x3A3A40); l.wing = new Color(0x26262B); l.dark = new Color(0x15151A); }
            if (id.startsWith("golden")) { l.body = new Color(0xE6B72E); l.wing = new Color(0xC8962A); l.stars = true; }
            if (id.startsWith("crystal")) { l.body = new Color(0xA8E0F0); l.wing = new Color(0x84C4DC); l.stars = true; }
        }
        if (id.startsWith("santa")) {
            l.hat = new Color(0xD02828);
        }
        if (id.startsWith("rain")) {
            l.coat = new Color(0xF2C230);
        }
        l.wreath = id.startsWith("flower");
        return l;
    }

    // Рисуем в координатах фона.
    public void paint(Graphics2D g0, Skins.Skin foxSkin, Skins.Skin gooseSkin) {
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        Look foxLook = look(foxSkin, true);
        Look gooseLook = look(gooseSkin, false);
        for (Runner r : runners) {
            double sc = r.size / 100.0;
            double bob = Math.abs(Math.sin(r.phase)) * (r.fox ? 5 : 4);
            if (r.hop > 0) {
                bob += Math.sin(Math.PI * (1 - r.hop / 0.6)) * 34;
            }
            // тень остаётся на земле
            g.setColor(new Color(0, 0, 0, 55));
            g.fill(new Ellipse2D.Double(r.x - 38 * sc, r.y + 36 * sc, 76 * sc, 10 * sc));
            AffineTransform old = g.getTransform();
            g.translate(r.x, r.y - bob * sc);
            g.scale(r.vx > 0 ? sc : -sc, sc);
            if (r.fox) {
                drawFox(g, r.phase, foxLook);
            } else {
                drawGoose(g, r.phase, gooseLook);
            }
            g.setTransform(old);
        }
        g.dispose();
    }

    private static Color mix(Color a, Color b, double t) {
        return new Color((int) (a.getRed() + (b.getRed() - a.getRed()) * t), (int) (a.getGreen() + (b.getGreen() - a.getGreen()) * t),
                (int) (a.getBlue() + (b.getBlue() - a.getBlue()) * t));
    }

    // Нога из двух звеньев: углы от вертикали вниз, вперёд положительные.
    private static void limb(Graphics2D g, double x, double y, double a1, double l1, double a2, double l2, double w, Color c,
                             Color foot, double footLen) {
        double kx = x + Math.sin(a1) * l1;
        double ky = y + Math.cos(a1) * l1;
        double fx = kx + Math.sin(a2) * l2;
        double fy = ky + Math.cos(a2) * l2;
        g.setStroke(new BasicStroke((float) w, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(c);
        g.draw(new Line2D.Double(x, y, kx, ky));
        g.draw(new Line2D.Double(kx, ky, fx, fy));
        g.setColor(foot);
        g.setStroke(new BasicStroke((float) (w * 0.9), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Double(fx, fy, fx + footLen, fy + 1));
    }

    // Походка: поднятая вперёд нога сгибает «колено».
    private static double[] stride(double phase, double swing, double bend) {
        double a1 = swing * Math.sin(phase);
        double lift = Math.max(0, Math.cos(phase));
        double a2 = a1 - bend * lift - 0.15;
        return new double[]{a1, a2};
    }

    // ---------- Лиса (смотрит вправо, земля на y = +40) ----------
    private void drawFox(Graphics2D g, double p, Look l) {
        Color leg = l.dark;
        Color farLeg = mix(l.dark, l.body, 0.25);
        double pitch = Math.sin(p * 2) * 0.05;
        // дальние ноги
        double[] hf = stride(p + 1.9, 0.9, 0.9);
        double[] ff = stride(p + 0.5, 0.9, 0.9);
        limb(g, -22, 6, hf[0], 17, hf[1], 17, 8, farLeg, farLeg, 6);
        limb(g, 20, 6, ff[0], 17, ff[1], 17, 8, farLeg, farLeg, 6);
        // хвост: машет
        double s1 = Math.sin(p * 1.0) * 6;
        double s2 = Math.sin(p * 1.0 - 0.8) * 9;
        double s3 = Math.sin(p * 1.0 - 1.6) * 12;
        CubicCurve2D tail = new CubicCurve2D.Double(-30, 0, -48, -8 + s1, -60, -2 + s2, -74, -12 + s3);
        g.setStroke(new BasicStroke(21, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(l.body);
        g.draw(tail);
        CubicCurve2D left = new CubicCurve2D.Double();
        CubicCurve2D right = new CubicCurve2D.Double();
        tail.subdivide(left, right);
        CubicCurve2D tip = new CubicCurve2D.Double();
        CubicCurve2D rest = new CubicCurve2D.Double();
        right.subdivide(tip, rest);
        g.setStroke(new BasicStroke(17, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(l.light);
        g.draw(rest);
        // тело
        AffineTransform keep = g.getTransform();
        g.rotate(pitch);
        g.setColor(l.body);
        Path2D body = new Path2D.Double();
        body.moveTo(-34, 2);
        body.curveTo(-34, -14, -8, -17, 14, -15);
        body.curveTo(30, -14, 36, -4, 32, 8);
        body.curveTo(26, 18, -2, 18, -22, 15);
        body.curveTo(-32, 13, -34, 8, -34, 2);
        body.closePath();
        g.fill(body);
        g.setColor(l.light);
        g.fill(new Ellipse2D.Double(-18, 6, 48, 12));
        g.setColor(l.body);
        if (l.coat != null) {            // дождевик
            g.setColor(l.coat);
            g.fill(new java.awt.geom.RoundRectangle2D.Double(-22, -17, 44, 12, 10, 10));
        }
        if (l.stars) {
            g.setColor(new Color(255, 255, 255, 200));
            for (int i = 0; i < 4; i++) {
                double tw = 0.5 + 0.5 * Math.sin(p * 1.5 + i * 1.7);
                g.fill(new Ellipse2D.Double(-20 + i * 14, -8 + (i % 2) * 6, 2.5 * tw + 1, 2.5 * tw + 1));
            }
        }
        g.setTransform(keep);
        // ближние ноги
        double[] hn = stride(p, 0.9, 0.9);
        double[] fn = stride(p + 2.4, 0.9, 0.9);
        limb(g, -20, 8, hn[0], 17, hn[1], 17, 9, leg, leg, 7);
        limb(g, 22, 8, fn[0], 17, fn[1], 17, 9, leg, leg, 7);
        // голова
        double hb = Math.sin(p * 2 + 0.6) * 2.2;
        AffineTransform k2 = g.getTransform();
        g.translate(34, -8 + hb);
        g.rotate(-pitch * 1.5 + Math.sin(p * 2) * 0.05);
        // шея
        g.setColor(l.body);
        g.fill(new Ellipse2D.Double(-12, -6, 24, 20));
        // дальнее ухо
        g.setColor(mix(l.body, l.dark, 0.35));
        double ear = Math.sin(p * 3) * 1.5;
        Path2D e1 = new Path2D.Double();
        e1.moveTo(2, -10);
        e1.lineTo(4 + ear, -28);
        e1.lineTo(12, -11);
        e1.closePath();
        g.fill(e1);
        // череп и морда
        g.setColor(l.body);
        g.fill(new Ellipse2D.Double(-8, -14, 26, 22));
        Path2D snout = new Path2D.Double();
        snout.moveTo(10, -9);
        snout.lineTo(32, 0);
        snout.lineTo(11, 6);
        snout.closePath();
        g.fill(snout);
        g.setColor(l.light);
        Path2D cheek = new Path2D.Double();
        cheek.moveTo(6, 2);
        cheek.lineTo(26, 3);
        cheek.lineTo(10, 9);
        cheek.closePath();
        g.fill(cheek);
        g.setColor(l.dark);
        g.fill(new Ellipse2D.Double(28.5, -3.5, 5.5, 5));
        g.fill(new Ellipse2D.Double(11, -7, 3.6, 3.6));
        // ближнее ухо
        g.setColor(l.body);
        Path2D e2 = new Path2D.Double();
        e2.moveTo(-5, -9);
        e2.lineTo(-4 - ear, -29);
        e2.lineTo(6, -12);
        e2.closePath();
        g.fill(e2);
        g.setColor(l.dark);
        Path2D e3 = new Path2D.Double();
        e3.moveTo(-3, -11);
        e3.lineTo(-3 - ear, -23);
        e3.lineTo(3, -12);
        e3.closePath();
        g.fill(e3);
        if (l.hat != null) {
            drawHat(g, l.hat, -3 - ear, -27);
        }
        if (l.wreath) {
            drawWreath(g, 2, -10);
        }
        g.setTransform(k2);
        sparkle(g, p, l);
    }

    private static void drawHat(Graphics2D g, Color c, double x, double y) {
        Path2D hat = new Path2D.Double();
        hat.moveTo(x - 10, y + 6);
        hat.curveTo(x - 8, y - 8, x + 4, y - 14, x + 16, y - 10);
        hat.lineTo(x + 12, y + 6);
        hat.closePath();
        g.setColor(c);
        g.fill(hat);
        g.setColor(Color.WHITE);
        g.fill(new java.awt.geom.RoundRectangle2D.Double(x - 11, y + 2, 25, 6, 6, 6));
        g.fill(new Ellipse2D.Double(x + 12, y - 15, 8, 8));
    }

    private static void drawWreath(Graphics2D g, double x, double y) {
        Color[] cs = {new Color(0xF47FA8), Color.WHITE, new Color(0xF5D547), new Color(0xA48BE0)};
        for (int i = 0; i < 6; i++) {
            double a = Math.PI + i * (Math.PI / 5);
            g.setColor(new Color(0x5FA84A));
            g.fill(new Ellipse2D.Double(x + Math.cos(a) * 10 - 3, y + Math.sin(a) * 6 - 3, 6, 6));
            g.setColor(cs[i % cs.length]);
            g.fill(new Ellipse2D.Double(x + Math.cos(a) * 10 - 2, y + Math.sin(a) * 6 - 2, 4.5, 4.5));
        }
    }

    // Искры вокруг золотых и хрустальных.
    private static void sparkle(Graphics2D g, double p, Look l) {
        if (!l.stars || l.body.getRed() < 0x80 && l.body.getBlue() > 0x90 && false) {
            return;
        }
        for (int i = 0; i < 3; i++) {
            double t = (Math.sin(p * 1.3 + i * 2.1) + 1) / 2;
            double x = -30 + i * 30 + Math.sin(p + i) * 6;
            double y = -26 - i * 3 + Math.cos(p * 0.8 + i) * 6;
            g.setColor(new Color(255, 255, 255, (int) (60 + 190 * t)));
            double r = 1.5 + 2.5 * t;
            g.fill(new Line2D.Double(x - r * 2, y, x + r * 2, y).getBounds2D());
            g.fill(new Line2D.Double(x, y - r * 2, x, y + r * 2).getBounds2D());
            g.fill(new Ellipse2D.Double(x - r, y - r, r * 2, r * 2));
        }
    }

    // ---------- Гусь (смотрит вправо, земля на y = +40) ----------
    private void drawGoose(Graphics2D g, double p, Look l) {
        Color orange = new Color(0xF08A24);
        Color farOrange = new Color(0xC86E14);
        // дальнее крыло
        wing(g, p + 0.5, mix(l.wing, l.dark, 0.3), 1.0);
        // ноги
        double[] a = stride(p + Math.PI, 0.75, 1.0);
        double[] b = stride(p, 0.75, 1.0);
        limb(g, -2, 12, a[0], 14, a[1], 14, 4.5, farOrange, farOrange, 8);
        double pitch = Math.sin(p * 2) * 0.04 - 0.05;
        AffineTransform keep = g.getTransform();
        g.rotate(pitch);
        // хвост
        g.setColor(l.wing);
        Path2D tail = new Path2D.Double();
        tail.moveTo(-26, -2);
        tail.lineTo(-44, -8 + Math.sin(p * 2) * 2);
        tail.lineTo(-42, 4);
        tail.lineTo(-24, 8);
        tail.closePath();
        g.fill(tail);
        // шея
        double bob = Math.sin(p * 2 + 0.5) * 2.5;
        CubicCurve2D neck = new CubicCurve2D.Double(18, -6, 38, -8, 30, -32 + bob, 44, -34 + bob);
        g.setStroke(new BasicStroke(11, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(l.body);
        g.draw(neck);
        // тело
        Path2D body = new Path2D.Double();
        body.moveTo(-30, 0);
        body.curveTo(-30, -18, -2, -22, 20, -14);
        body.curveTo(34, -9, 34, 8, 20, 15);
        body.curveTo(4, 22, -26, 18, -30, 0);
        body.closePath();
        g.setColor(l.body);
        g.fill(body);
        g.setColor(new Color(0, 0, 0, 25));
        g.fill(new Ellipse2D.Double(-24, 7, 46, 10));
        if (l.coat != null) {
            g.setColor(l.coat);
            g.fill(new java.awt.geom.RoundRectangle2D.Double(-22, -18, 38, 12, 10, 10));
        }
        // голова и клюв
        double hx = 46;
        double hy = -34 + bob;
        g.setColor(l.body);
        g.fill(new Ellipse2D.Double(hx - 8, hy - 7, 17, 15));
        Path2D beak = new Path2D.Double();
        beak.moveTo(hx + 6, hy - 3);
        beak.lineTo(hx + 20, hy + 2);
        beak.lineTo(hx + 6, hy + 5);
        beak.closePath();
        g.setColor(orange);
        g.fill(beak);
        g.setColor(l.body.getRed() < 90 ? Color.WHITE : new Color(0x222222));
        g.fill(new Ellipse2D.Double(hx + 1, hy - 3.5, 3.2, 3.2));
        if (l.hat != null) {
            drawHat(g, l.hat, hx - 4, hy - 8);
        }
        if (l.wreath) {
            drawWreath(g, hx - 1, hy + 4);
        }
        g.setTransform(keep);
        // ближняя нога и крыло
        limb(g, 0, 12, b[0], 14, b[1], 14, 5, orange, orange, 9);
        wing(g, p, l.wing, 1.0);
        if (l.stars) {
            sparkle(g, p, l);
        }
    }

    // Крыло: взмахивает вокруг плеча.
    private static void wing(Graphics2D g, double p, Color c, double scale) {
        double ang = -0.35 + 0.95 * Math.sin(p * 2);       // вверх и вниз
        AffineTransform keep = g.getTransform();
        g.translate(2, -9);
        g.rotate(-ang * 0.9);
        Path2D w = new Path2D.Double();
        w.moveTo(2, 0);
        w.curveTo(-6, -20 * scale, -34, -30 * scale, -50, -22 * scale);
        w.curveTo(-40, -14 * scale, -24, -2, -4, 8);
        w.closePath();
        g.setColor(c);
        g.fill(w);
        g.setColor(new Color(0, 0, 0, 40));
        g.setStroke(new BasicStroke(1.2f));
        g.draw(new Line2D.Double(0, 0, -44, -20 * scale));
        g.draw(new Line2D.Double(-6, 4, -36, -10 * scale));
        g.setTransform(keep);
    }
}
