#ifndef MyAppVersion
  #define MyAppVersion "0.1.0"
#endif
#ifndef PublishDir
  #define PublishDir "..\\..\\artifacts\\windows-modern-x64"
#endif

[Setup]
AppId={{D9D2FBE1-7F0B-4A2C-8D25-12B7A80A1C42}
AppName=12
AppVersion={#MyAppVersion}
AppPublisher=JUSU TECH TEAM
DefaultDirName={localappdata}\\Programs\\12
DefaultGroupName=12
DisableProgramGroupPage=yes
PrivilegesRequired=lowest
ArchitecturesAllowed=x64
ArchitecturesInstallIn64BitMode=x64
MinVersion=10.0.19044
OutputDir=..\\..\\artifacts
OutputBaseFilename=12-windows-x64-setup
Compression=lzma2
SolidCompression=yes
WizardStyle=modern
UninstallDisplayName=12
UninstallDisplayIcon={app}\\12.exe
SetupLogging=yes
CloseApplications=yes
RestartApplications=no

[Languages]
Name: "english"; MessagesFile: "compiler:Default.isl"

[Tasks]
Name: "desktopicon"; Description: "Create a desktop shortcut"; GroupDescription: "Additional shortcuts:"; Flags: unchecked

[Files]
Source: "{#PublishDir}\\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs

[Icons]
Name: "{group}\\12"; Filename: "{app}\\12.exe"; WorkingDir: "{app}"
Name: "{autodesktop}\\12"; Filename: "{app}\\12.exe"; WorkingDir: "{app}"; Tasks: desktopicon

[Run]
Filename: "{app}\\12.exe"; Description: "Launch 12"; WorkingDir: "{app}"; Flags: postinstall nowait skipifsilent
