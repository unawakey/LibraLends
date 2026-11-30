#define MyAppName "LibraLends"
#define MyAppVersion "1.0.0"
#define MyAppPublisher "LibraLends Team"
#define MyAppURL "https://github.com/unawakey/LibraLends"
#define MyAppExeName "LibraLends.exe"

[Setup]
AppId={{B5BF306E-B453-4482-8648-E460A2EAF8A1}
AppName={#MyAppName}
AppVersion={#MyAppVersion}
AppPublisher={#MyAppPublisher}
AppPublisherURL={#MyAppURL}
AppSupportURL={#MyAppURL}
AppUpdatesURL={#MyAppURL}
DefaultDirName={autopf}\{#MyAppName}
UninstallDisplayIcon={app}\{#MyAppExeName}
ArchitecturesAllowed=x64os
ArchitecturesInstallIn64BitMode=x64os
DisableProgramGroupPage=yes
DisableDirPage=yes
UsePreviousAppDir=no
PrivilegesRequired=admin
OutputDir=..\target\distribution
OutputBaseFilename=LibraLends-1.0.0-Setup
SetupIconFile=assets\libralends.ico
SolidCompression=yes
WizardStyle=modern dynamic

[Languages]
Name: "english"; MessagesFile: "compiler:Default.isl"

[Tasks]
Name: "desktopicon"; Description: "{cm:CreateDesktopIcon}"; GroupDescription: "{cm:AdditionalIcons}"; Flags: unchecked

[Files]
Source: "configure-database.ps1"; DestDir: "{app}\installer"; Flags: ignoreversion
Source: "prerequisites\vc_redist.x64.exe"; Flags: dontcopy
Source: "..\target\packaging\LibraLends\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs
Source: "..\target\installer-input\mysql\*"; DestDir: "{app}\mysql"; Excludes: "\data\*,\my.ini"; Flags: ignoreversion recursesubdirs createallsubdirs
Source: "..\database\schema.sql"; DestDir: "{app}\database"; Flags: ignoreversion

[Icons]
Name: "{autoprograms}\{#MyAppName}"; Filename: "{app}\{#MyAppExeName}"
Name: "{autodesktop}\{#MyAppName}"; Filename: "{app}\{#MyAppExeName}"; Tasks: desktopicon

[Code]
function RunDatabaseScript(ScriptPath, Mode: String; var ResultCode: Integer): Boolean;
begin
  Result := Exec(ExpandConstant('{sys}\WindowsPowerShell\v1.0\powershell.exe'),
    '-NoProfile -NonInteractive -ExecutionPolicy Bypass -File "' + ScriptPath +
    '" -InstallDir "' + ExpandConstant('{app}') + '" -Mode ' + Mode,
    '', SW_SHOW, ewWaitUntilTerminated, ResultCode);
end;

function PrepareToInstall(var NeedsRestart: Boolean): String;
var
  ResultCode: Integer;
  Installed: Cardinal;
begin
  Result := '';
  if CompareText(ExpandConstant('{app}'), ExpandConstant('{autopf}\LibraLends')) <> 0 then
  begin
    Result := 'Install LibraLends only in its default Program Files directory.';
    Exit;
  end;
  ExtractTemporaryFile('configure-database.ps1');
  if not RunDatabaseScript(ExpandConstant('{tmp}\configure-database.ps1'), 'Preflight', ResultCode) then
  begin
    Result := 'Unable to start database safety checks.';
    Exit;
  end;
  if ResultCode <> 0 then
  begin
    Result := 'Database safety checks failed. Existing data, service, port 3307 or installation directory may be in use.';
    Exit;
  end;
  ExtractTemporaryFile('vc_redist.x64.exe');
  if not Exec(ExpandConstant('{tmp}\vc_redist.x64.exe'), '/install /quiet /norestart',
    '', SW_HIDE, ewWaitUntilTerminated, ResultCode) then
  begin
    Result := 'Unable to start Microsoft Visual C++ runtime installer.';
    Exit;
  end;
  if (ResultCode = 3010) or (ResultCode = 1641) then
  begin
    NeedsRestart := True;
    Result := 'Restart Windows, then run LibraLends Setup again.';
    Exit;
  end;
  if ResultCode = 1638 then
  begin
    if RegQueryDWordValue(HKLM64, 'SOFTWARE\Microsoft\VisualStudio\14.0\VC\Runtimes\x64', 'Installed', Installed) then
      if Installed = 1 then Exit;
  end;
  if ResultCode <> 0 then
    Result := 'Microsoft Visual C++ runtime installation failed. Exit code: ' + IntToStr(ResultCode);
end;

procedure CurStepChanged(CurStep: TSetupStep);
var
  ResultCode: Integer;
begin
  if CurStep = ssPostInstall then
  begin
    WizardForm.StatusLabel.Caption := 'Configuring LibraLends database...';
    if not RunDatabaseScript(ExpandConstant('{app}\installer\configure-database.ps1'), 'Install', ResultCode) then
      RaiseException('Unable to start database configuration.');
    if ResultCode <> 0 then
      RaiseException('Database configuration failed. Existing database files have been preserved.');
  end;
end;

function InitializeUninstall(): Boolean;
var
  ResultCode: Integer;
begin
  Result := False;
  if RunDatabaseScript(ExpandConstant('{app}\installer\configure-database.ps1'), 'Uninstall', ResultCode) then
    Result := ResultCode = 0;
  if not Result then
    MsgBox('Could not safely unregister the LibraLends database service. Uninstallation cancelled.', mbError, MB_OK);
end;
