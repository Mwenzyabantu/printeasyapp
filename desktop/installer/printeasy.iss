; Curated Inno Setup Installer for Print Easy Desktop (Windows)
; Produces: PrintEasy-Setup-1.0.0.exe with custom branding, icon, side banner,
; per-user install (no admin UAC prompt required), license, shortcuts, and clean uninstaller.

#define MyAppName "Print Easy"
#define MyAppVersion "1.0.0"
#define MyAppPublisher "Print Easy"
#define MyAppURL "https://gen-lang-client-0139158060.web.app"
#define MyAppExeName "PrintEasy.exe"
#define AppDistDir "..\build\compose\binaries\main\app\PrintEasy"

[Setup]
AppId={{7A2B5D14-6C92-4F9E-B1C8-9A4E12F0C3A1}
AppName={#MyAppName}
AppVersion={#MyAppVersion}
AppVerName={#MyAppName} {#MyAppVersion}
AppPublisher={#MyAppPublisher}
AppPublisherURL={#MyAppURL}
AppSupportURL={#MyAppURL}
AppUpdatesURL={#MyAppURL}
DefaultDirName={localappdata}\Programs\PrintEasy
DefaultGroupName={#MyAppName}
PrivilegesRequired=lowest
DisableProgramGroupPage=auto
AllowNoIcons=yes
LicenseFile=LICENSE.txt
OutputDir=output
OutputBaseFilename=PrintEasy-Setup-{#MyAppVersion}
SetupIconFile=PrintEasy.ico
UninstallDisplayIcon={app}\{#MyAppExeName}
UninstallDisplayName={#MyAppName} Desktop
WizardStyle=modern
WizardImageFile=wizard_side.bmp
WizardSmallImageFile=wizard_small.bmp
WizardImageStretch=yes
Compression=lzma2/ultra64
SolidCompression=yes
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
VersionInfoVersion=1.0.0.0
VersionInfoCompany={#MyAppPublisher}
VersionInfoDescription={#MyAppName} Desktop Setup — Print Studio & File Sync
VersionInfoCopyright=Copyright (c) 2026 {#MyAppPublisher}
VersionInfoProductName={#MyAppName} Desktop
VersionInfoProductVersion={#MyAppVersion}
CloseApplications=yes

[Languages]
Name: "english"; MessagesFile: "compiler:Default.isl"

[Tasks]
Name: "desktopicon"; Description: "Create a &Desktop shortcut"; GroupDescription: "Shortcuts:"
Name: "autostart"; Description: "Launch {#MyAppName} automatically when I sign in to Windows"; GroupDescription: "Startup options:"; Flags: unchecked

[Files]
Source: "{#AppDistDir}\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs

[Icons]
Name: "{group}\{#MyAppName}"; Filename: "{app}\{#MyAppExeName}"; IconFilename: "{app}\{#MyAppExeName}"
Name: "{group}\Uninstall {#MyAppName}"; Filename: "{uninstallexe}"
Name: "{autodesktop}\{#MyAppName}"; Filename: "{app}\{#MyAppExeName}"; IconFilename: "{app}\{#MyAppExeName}"; Tasks: desktopicon
Name: "{userstartup}\{#MyAppName}"; Filename: "{app}\{#MyAppExeName}"; Tasks: autostart

[Run]
Filename: "{app}\{#MyAppExeName}"; Description: "Open {#MyAppName} after finishing"; Flags: nowait postinstall skipifsilent
