package frontend.ui;

import backend.bot.*;
import backend.core.*;
import backend.modes.*;
import frontend.achievements.*;
import frontend.effects.*;
import frontend.graphics.*;
import frontend.sound.*;
import frontend.themes.*;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Rectangle;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSlider;
import javax.swing.plaf.basic.BasicSliderUI;

// Настройки громкости: общая, звуки (эффекты) и фоновые звуки, плюс выключатель звука.
// Страница в главном меню (с кнопкой «Назад») и такое же окно из меню игры.
public class VolumePanel extends JPanel {
    private final MenuStyle.Button backButton;

    // Страница главного меню.
    public VolumePanel(Runnable onBack) {
        setOpaque(false);
        setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
        add(Box.createVerticalGlue());
        JLabel title = new JLabel("Громкость");
        title.setFont(new Font(Font.SERIF, Font.BOLD, 30));
        title.setForeground(MenuStyle.ORANGE_DOWN);
        title.setAlignmentX(Component.CENTER_ALIGNMENT);
        add(title);
        add(Box.createVerticalStrut(14));
        add(createSliders());
        add(Box.createVerticalStrut(14));
        backButton = new MenuStyle.Button("Назад");
        backButton.setPreferredSize(new Dimension(380, 44));
        backButton.setMaximumSize(new Dimension(380, 44));
        backButton.setAlignmentX(Component.CENTER_ALIGNMENT);
        backButton.addActionListener(e -> onBack.run());
        add(backButton);
        add(Box.createVerticalGlue());
    }

    public JComponent getFocusButton() {
        return backButton;
    }

    // Окно из меню игры.
    public static void showDialog(java.awt.Component owner) {
        JPanel content = new JPanel();
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
        content.setOpaque(false);
        content.add(createSliders());
        content.add(Box.createVerticalStrut(10));
        MenuStyle.Button close = new MenuStyle.Button("Готово");
        close.setPreferredSize(new Dimension(380, 42));
        close.setMaximumSize(new Dimension(380, 42));
        close.setAlignmentX(Component.CENTER_ALIGNMENT);
        GameDialog.installKeys(close);
        content.add(close);
        javax.swing.JDialog dialog = GameDialog.create(owner, "Громкость", content, 0, 0);
        close.addActionListener(e -> dialog.dispose());
        dialog.pack();
        dialog.setLocationRelativeTo(owner);
        dialog.setVisible(true);
    }

    // Три ползунка и выключатель звука.
    private static JPanel createSliders() {
        JPanel box = new JPanel();
        box.setOpaque(false);
        box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));
        box.setAlignmentX(Component.CENTER_ALIGNMENT);
        box.add(row("Общая громкость", Settings::getMasterVolume, Settings::setMasterVolume, null));
        box.add(Box.createVerticalStrut(8));
        box.add(row("Звуки действий", Settings::getSfxVolume, Settings::setSfxVolume, () -> Sounds.play("flower")));
        box.add(Box.createVerticalStrut(8));
        box.add(row("Фоновые звуки", Settings::getAmbientVolume, Settings::setAmbientVolume, null));
        box.add(Box.createVerticalStrut(10));
        JCheckBox mute = new JCheckBox("Звук включён", Settings.isSound());
        mute.setOpaque(false);
        mute.setFont(MenuStyle.font(Font.BOLD, 14));
        mute.setForeground(MenuStyle.TEXT);
        mute.setAlignmentX(Component.CENTER_ALIGNMENT);
        mute.setFocusable(false);
        mute.addActionListener(e -> Settings.setSound(mute.isSelected()));
        box.add(mute);
        box.setMaximumSize(new Dimension(380, 230));
        return box;
    }

    private static JPanel row(String name, IntSupplier get, IntConsumer set, Runnable preview) {
        JPanel row = new JPanel();
        row.setOpaque(false);
        row.setLayout(new BoxLayout(row, BoxLayout.Y_AXIS));
        row.setMaximumSize(new Dimension(380, 60));
        row.setPreferredSize(new Dimension(380, 56));
        JPanel head = new JPanel(new java.awt.BorderLayout());
        head.setOpaque(false);
        JLabel label = new JLabel(name);
        label.setFont(MenuStyle.font(Font.BOLD, 14));
        label.setForeground(MenuStyle.TEXT);
        JLabel value = new JLabel(get.getAsInt() + "%");
        value.setFont(MenuStyle.font(Font.BOLD, 14));
        value.setForeground(MenuStyle.ORANGE_DOWN);
        head.add(label, java.awt.BorderLayout.WEST);
        head.add(value, java.awt.BorderLayout.EAST);
        JSlider slider = new JSlider(0, 100, get.getAsInt());
        slider.setOpaque(false);
        slider.setFocusable(true);
        slider.setUI(new OrangeSliderUI(slider));
        slider.setPreferredSize(new Dimension(380, 26));
        slider.addChangeListener(e -> {
            set.accept(slider.getValue());
            value.setText(slider.getValue() + "%");
            if (preview != null && !slider.getValueIsAdjusting()) {
                preview.run();      // отпустили ползунок: проигрываем пример звука
            }
        });
        row.add(head);
        row.add(slider);
        return row;
    }

    // Ползунок в стиле меню: дорожка и круглая оранжевая ручка.
    private static class OrangeSliderUI extends BasicSliderUI {
        OrangeSliderUI(JSlider slider) {
            super(slider);
        }

        @Override
        public void paintTrack(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Rectangle t = trackRect;
            int h = 8;
            int y = t.y + t.height / 2 - h / 2;
            g.setColor(new Color(0xE3DCCB));
            g.fill(new RoundRectangle2D.Double(t.x, y, t.width, h, h, h));
            int filled = thumbRect.x + thumbRect.width / 2 - t.x;
            g.setColor(MenuStyle.ORANGE_DOWN);
            g.fill(new RoundRectangle2D.Double(t.x, y, Math.max(h, filled), h, h, h));
            g.dispose();
        }

        @Override
        public void paintThumb(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            Rectangle r = thumbRect;
            int d = Math.min(r.width, r.height) - 2;
            double x = r.x + (r.width - d) / 2.0;
            double y = r.y + (r.height - d) / 2.0;
            g.setColor(new Color(0, 0, 0, 50));
            g.fill(new Ellipse2D.Double(x + 1, y + 2, d, d));
            g.setColor(new Color(0xFFF6E4));
            g.fill(new Ellipse2D.Double(x, y, d, d));
            g.setColor(MenuStyle.ORANGE_DOWN);
            g.setStroke(new BasicStroke(2.2f));
            g.draw(new Ellipse2D.Double(x + 1, y + 1, d - 2, d - 2));
            g.dispose();
        }

        @Override
        protected Dimension getThumbSize() {
            return new Dimension(22, 22);
        }

        @Override
        public void paintFocus(Graphics g) {
        }
    }
}
