# Fox and Geese

Полноценная версия игры «Лиса и гуси» на Java 17 и Swing.

## Сборка и запуск

- Windows: `Play.bat` или `build.bat`
- Linux/macOS: `bash build.sh`
- Основной класс: `frontend.ui.Main`

Исходный код находится в `src/`, ресурсы — в `src/sources/`.

## Проект

Это отдельный игровой репозиторий. Учебные лабораторные работы и временные файлы из исходного репозитория сюда не переносятся.

## Статус переноса

Идёт перенос полной версии из `ASDser/course`. Бинарные ресурсы будут добавлены отдельным этапом.

## Оригинальный README

Лиса и гуси (курсовая АСД, вариант 17). Java 17+, Swing.

КАК ЗАПУСТИТЬ
1. Двойной щелчок по Play.bat (нужна установленная Java 17 или новее).
   Можно и двойным щелчком по FoxAndGeese.jar.
2. Настоящая программа .exe с иконкой лисы (Java внутри, на другом компьютере Java не нужна):
   двойной щелчок по build_exe.bat (нужен JDK 17+). Через минуту появится папка exe\FoxAndGeese,
   в ней FoxAndGeese.exe. Из неё можно сделать ярлык на рабочий стол.
3. Из исходников: java -cp out frontend.ui.Main (после сборки: mkdir out &&
   javac -encoding UTF-8 -d out $(find src -name "*.java"),
   запускать из папки course: картинки лежат в src/sources).

ЕСЛИ МЕНЯЛИ КОД: build.bat (Windows) или ./build.sh (Linux, macOS) заново собирают FoxAndGeese.jar.

ФАЙЛЫ
src/backend/bot/          бот: поиск MiniMax и альфа-бета, оценка позиции, таблица позиций
src/backend/modes/        режимы игры: контроллер (человек и компьютер, два игрока)
src/backend/core/         основа: правила, поле, ходы, состояние партии, задачи
src/frontend/ui/          поле и меню, окно, правила, статистика, настройки, ползунки громкости, наряды
src/frontend/graphics/    фон, картинки персонажей, курсоры, наряды (загрузка)
src/frontend/effects/     эффекты тем и анимация (в том числе бегущие по фону звери)
src/frontend/themes/      тематические сцены: дождь, смена суток
src/frontend/sound/       всё, что связано со звуком
src/frontend/achievements/ достижения
src/sources/              cursor, background, characters (и skins), sounds (ambient и other)
icon.ico            иконка для .exe
FoxAndGeese.jar     готовая игра
Play.bat            запуск двойным щелчком
build.bat, build.sh сборка jar
build_exe.bat       сборка .exe

Проверка без окна (компьютер против компьютера + сравнение MiniMax и альфа-бета):
java -cp out backend.core.ConsoleDemo 6

УСТАНОВЩИК ДЛЯ WINDOWS
----------------------
Готовый установщик FoxAndGeese-Setup.exe (игра вместе с Java внутри, ставится без прав администратора,
создаёт ярлык на рабочем столе и в меню "Пуск") лежит в разделе Releases репозитория на GitHub.
Его автоматически собирает GitHub Actions (файл .github/workflows/build-installer.yml в корне репозитория).
Если Windows пишет "неизвестный издатель": нажмите "Подробнее" -> "Выполнить в любом случае"
(установщик не подписан сертификатом).

Собрать установщик самому (Windows, нужны JDK 17+ и Inno Setup 6): запустите installer\build_installer.bat.
Результат: installer\output\FoxAndGeese-Setup.exe.
