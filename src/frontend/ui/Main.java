package frontend.ui;

import backend.bot.*;
import backend.core.*;
import backend.modes.*;
import frontend.achievements.*;
import frontend.effects.*;
import frontend.graphics.*;
import frontend.sound.*;
import frontend.themes.*;

import javax.swing.SwingUtilities;

// Точка входа: запускает окно игры.
// Запуск: java -cp out frontend.ui.Main
public class Main {
    public static void main(String[] args) {
        Settings.getTheme();   // читаем настройки до создания окон: так цвета меню сразу под выбранную тему
        SwingUtilities.invokeLater(() -> {
            GameWindow window = new GameWindow();
            window.setVisible(true);
        });
    }
}
