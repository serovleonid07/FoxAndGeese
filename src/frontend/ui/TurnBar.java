package frontend.ui;

import backend.bot.*;
import backend.core.*;
import backend.modes.*;
import frontend.achievements.*;
import frontend.effects.*;
import frontend.graphics.*;
import frontend.sound.*;
import frontend.themes.*;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import javax.swing.JComponent;

// Полоска времени на ход (партия двух игроков). Полоска убывает слева направо,
// цвет меняется: зелёный, потом жёлтый, потом красный. Внутри написано, сколько секунд осталось.
public class TurnBar extends JComponent {
    private long totalMs = 1;      // сколько всего времени даётся на ход (в миллисекундах)
    private long leftMs = 1;       // сколько осталось

    public TurnBar() {
        setPreferredSize(new Dimension(100, 24));
        setOpaque(false);
    }

    // Задаёт, сколько времени осталось и сколько всего давалось.
    public void setTime(long leftMs, long totalMs) {
        this.leftMs = Math.max(0, leftMs);
        this.totalMs = Math.max(1, totalMs);
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g0) {
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        int w = getWidth();
        int h = getHeight();
        double part = (double) leftMs / totalMs;           // доля оставшегося времени: от 0 до 1

        g.setColor(new Color(0xE3DCCB));                    // пустая часть
        g.fillRect(0, 0, w, h);
        Color fill = part > 0.5 ? new Color(0x2E9E4F) : (part > 0.25 ? new Color(0xE0A31B) : new Color(0xC62828));
        g.setColor(fill);
        g.fillRect(0, 0, (int) (w * part), h);

        // Надпись по центру: осталось секунд (округляем вверх, чтобы 0 не показывать, пока время идёт).
        String text = "Осталось: " + ((leftMs + 999) / 1000) + " с";
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
        FontMetrics fm = g.getFontMetrics();
        int x = (w - fm.stringWidth(text)) / 2;
        int y = (h - fm.getHeight()) / 2 + fm.getAscent();
        g.setColor(new Color(0, 0, 0, 90));                 // тень, чтобы текст читался на любом цвете
        g.drawString(text, x + 1, y + 1);
        g.setColor(Color.WHITE);
        g.drawString(text, x, y);
        g.dispose();
    }
}
