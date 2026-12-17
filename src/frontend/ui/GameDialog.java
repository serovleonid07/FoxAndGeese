package frontend.ui;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.RenderingHints;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import javax.swing.AbstractAction;
import javax.swing.AbstractButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;

// Свои окна вместо системных: скруглённая карточка в цветах темы, кнопки как в меню, управление с клавиатуры.
public class GameDialog {
    // Окно без рамки с карточкой нужного размера (size 0 = по содержимому). Содержимое кладём в центр.
    public static JDialog create(Component parent, String title, JComponent content, int width, int height) {
        Window owner = parent instanceof Window ? (Window) parent : (parent == null ? null : SwingUtilities.getWindowAncestor(parent));
        JDialog dialog = new JDialog(owner, title, java.awt.Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setUndecorated(true);
        boolean round = false;
        try {
            if (GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice()
                    .isWindowTranslucencySupported(java.awt.GraphicsDevice.WindowTranslucency.PERPIXEL_TRANSLUCENT)) {
                dialog.setBackground(new Color(0, 0, 0, 0));
                round = true;
            }
        } catch (Exception e) {
            // Не получилось: останется прямоугольная карточка.
        }
        final boolean rounded = round;
        JPanel card = new JPanel(new BorderLayout()) {
            @Override
            protected void paintComponent(Graphics g0) {
                Graphics2D g = (Graphics2D) g0.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                int arc = rounded ? 30 : 0;
                Color c = MenuStyle.CARD;
                g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), 248));
                g.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, arc, arc);
                g.setColor(MenuStyle.BORDER);
                g.setStroke(new BasicStroke(2f));
                g.drawRoundRect(1, 1, getWidth() - 3, getHeight() - 3, arc, arc);
                g.dispose();
            }
        };
        card.setOpaque(false);
        card.setBorder(new EmptyBorder(14, 20, 14, 20));
        if (title != null) {
            JLabel head = new JLabel(title, JLabel.CENTER);
            head.setFont(new Font(Font.SERIF, Font.BOLD, 26));
            head.setForeground(MenuStyle.ORANGE_DOWN);
            head.setBorder(new EmptyBorder(0, 0, 8, 0));
            card.add(head, BorderLayout.NORTH);
        }
        card.add(content, BorderLayout.CENTER);
        dialog.setContentPane(card);
        if (width > 0) {
            dialog.setSize(width, height);
        } else {
            dialog.pack();
        }
        dialog.setLocationRelativeTo(parent);
        card.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "close");
        card.getActionMap().put("close", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                dialog.dispose();
            }
        });
        return dialog;
    }

    // Окно с сообщением и кнопками. Возвращает номер нажатой кнопки или -1 (закрыли клавишей Esc).
    public static int choose(Component parent, String title, String message, String... options) {
        int[] result = {-1};
        JTextArea text = new JTextArea(message);
        text.setEditable(false);
        text.setFocusable(false);
        text.setOpaque(false);
        text.setLineWrap(true);
        text.setWrapStyleWord(true);
        text.setFont(MenuStyle.font(Font.PLAIN, 17));
        text.setForeground(MenuStyle.TEXT);
        text.setBorder(new EmptyBorder(6, 6, 14, 6));
        int cols = Math.max(1, options.length);
        int width = Math.max(420, Math.min(640, cols * 210 + 40));
        text.setPreferredSize(new Dimension(width - 40, 20 + 24 * (1 + message.length() * 10 / (width - 60) + message.split("\n").length)));

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.CENTER, 12, 0));
        buttons.setOpaque(false);
        JPanel content = new JPanel(new BorderLayout());
        content.setOpaque(false);
        content.add(text, BorderLayout.CENTER);
        content.add(buttons, BorderLayout.SOUTH);
        JDialog dialog = create(parent, title, content, 0, 0);
        AbstractButton[] list = new AbstractButton[options.length];
        for (int i = 0; i < options.length; i++) {
            final int index = i;
            MenuStyle.Button b = new MenuStyle.Button(options[i]);
            b.setFont(MenuStyle.font(Font.BOLD, 16));
            b.setPreferredSize(new Dimension(Math.max(160, options[i].length() * 11 + 40), 44));
            b.addActionListener(e -> {
                result[0] = index;
                dialog.dispose();
            });
            list[i] = b;
            buttons.add(b);
        }
        for (AbstractButton b : list) {
            installKeys(b);
        }
        dialog.pack();
        dialog.setLocationRelativeTo(parent);
        if (list.length > 0) {
            SwingUtilities.invokeLater(() -> list[0].requestFocusInWindow());
        }
        dialog.setVisible(true);
        return result[0];
    }

    public static void message(Component parent, String title, String message) {
        choose(parent, title, message, "Понятно");
    }

    // Стрелки переключают кнопки, Enter нажимает.
    public static void installKeys(AbstractButton b) {
        bind(b, KeyEvent.VK_ENTER, b::doClick);
        bind(b, KeyEvent.VK_LEFT, b::transferFocusBackward);
        bind(b, KeyEvent.VK_UP, b::transferFocusBackward);
        bind(b, KeyEvent.VK_RIGHT, b::transferFocus);
        bind(b, KeyEvent.VK_DOWN, b::transferFocus);
    }

    private static void bind(JComponent c, int key, Runnable action) {
        String name = "gd" + key;
        c.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(key, 0), name);
        c.getActionMap().put(name, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                action.run();
            }
        });
    }
}
