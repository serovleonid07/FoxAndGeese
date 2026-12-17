# Project architecture

## Current structure

The project is a Java 17 desktop game. The code is separated by responsibility:

- `backend/core` — board representation, game rules, legal moves, game state, puzzles, and puzzle solving.
- `backend/bot` — computer-player search, position evaluation, and the transposition table.
- `backend/modes` — game-session orchestration, human/computer turns, undo, and puzzle flow.
- `backend/services` — versioned game-save files and atomic persistence.
- `frontend/ui` — Swing windows, menus, panels, and user interaction.
- `frontend/graphics`, `frontend/themes`, `frontend/effects`, `frontend/sound` — presentation and audiovisual behavior.
- `src/sources` — images, sounds, cursors, and other runtime assets.
- `tests` — dependency-free regression checks for the rules and controller.

## Dependency direction

The backend must not import Swing, AWT, or any package from `frontend`. The UI calls the controller; the controller works with game rules and AI; the core does not know how the game is displayed.

Computer turns are calculated from a copied game position. The result is applied only if the current game version, position hash, move count, player, and difficulty still match the request. The desktop UI runs the calculation in a `SwingWorker`, keeping rendering and input responsive.

Normal games can be saved to `~/.foxandgeese/save.properties` (or the equivalent home directory on Windows). The save stores the board, active player, total move count, player types, and AI difficulty. Undo history and puzzle progress are not included. Saves use a temporary file and an atomic replacement where the file system supports it.

## Build and verification

Requirements: JDK 17 or newer.

- Windows build: `build.bat`
- Linux/macOS build: `bash build.sh`
- Windows tests: `test.bat`
- Linux/macOS tests: `bash test.sh`

The test runner compiles the source and regression tests, checks that backend packages do not depend on desktop UI classes, and runs the test suite without an external testing library.

## Planned separation

The current package structure is a foundation for a later split into Core, AI, Services, Assets, Desktop, and Web modules. That split should be performed incrementally, with the desktop game remaining buildable after every change. The same game rules and AI should be reusable by a future non-Swing client.
