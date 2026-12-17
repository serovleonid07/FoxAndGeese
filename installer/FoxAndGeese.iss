; Сценарий установщика (Inno Setup 6). Собирает один файл FoxAndGeese-Setup.exe.
; Игра (вместе со встроенной Java) лежит в ..\exe\FoxAndGeese, её делает jpackage (см. build_installer.bat).
; Установка не требует прав администратора: игра ставится в папку пользователя.

#define AppName "Лиса и гуси"
#define AppVersion "1.0"
#define AppExe "FoxAndGeese.exe"

[Setup]
AppId={{6D2F4B8E-3C71-4A59-9E0B-5F1A7C2D8E41}
AppName={#AppName}
AppVersion={#AppVersion}
DefaultDirName={autopf}\FoxAndGeese
DefaultGroupName={#AppName}
DisableProgramGroupPage=yes
PrivilegesRequired=lowest
OutputDir=output
OutputBaseFilename=FoxAndGeese-Setup
SetupIconFile=..\icon.ico
UninstallDisplayIcon={app}\{#AppExe}
Compression=lzma2/max
SolidCompression=yes
WizardStyle=modern
ArchitecturesInstallIn64BitMode=x64compatible

[Languages]
Name: "russian"; MessagesFile: "compiler:Languages\Russian.isl"

[Tasks]
Name: "desktopicon"; Description: "Создать ярлык на рабочем столе"; GroupDescription: "Дополнительно:"

[Files]
Source: "..\exe\FoxAndGeese\*"; DestDir: "{app}"; Flags: recursesubdirs createallsubdirs ignoreversion

[Icons]
Name: "{autoprograms}\{#AppName}"; Filename: "{app}\{#AppExe}"
Name: "{autodesktop}\{#AppName}"; Filename: "{app}\{#AppExe}"; Tasks: desktopicon

[Run]
Filename: "{app}\{#AppExe}"; Description: "Запустить игру"; Flags: nowait postinstall skipifsilent
