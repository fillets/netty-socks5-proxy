; Inno Setup script: packs jpackage app-image (dist\NettySocks5Proxy) into one installer .exe
; Run from repo root: ISCC packaging\NettySocks5Proxy.iss
; Or: scripts\package-inno-installer.bat

#define MyAppName "NettySocks5Proxy"
#define MyAppVersion "1.0.0"
#define AppSource "..\dist\NettySocks5Proxy"

[Setup]
AppId={{D4F8E2A1-6B3C-5D7E-9F0A-1B2C3D4E5F60}
AppName={#MyAppName}
AppVersion={#MyAppVersion}
AppPublisher=nettyproxy
DefaultDirName={autopf}\{#MyAppName}
DefaultGroupName={#MyAppName}
OutputDir=..\dist\inno-installer
OutputBaseFilename=NettySocks5Proxy-Setup-{#MyAppVersion}
Compression=lzma2
SolidCompression=yes
ArchitecturesInstallIn64BitMode=x64compatible
DisableProgramGroupPage=yes
PrivilegesRequired=admin

[Languages]
Name: "english"; MessagesFile: "compiler:Default.isl"

[Files]
Source: "{#AppSource}\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs

[Icons]
Name: "{autoprograms}\{#MyAppName}"; Filename: "{app}\{#MyAppName}.exe"

[Run]
Filename: "{app}\{#MyAppName}.exe"; Description: "{cm:LaunchProgram,{#StringChange(MyAppName, '&', '&&')}}"; Flags: nowait postinstall skipifsilent
