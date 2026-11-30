param(
    [Parameter(Mandatory=$true)][string]$InstallDir,
    [ValidateSet('Preflight','Install','Uninstall')][string]$Mode = 'Install'
)
$ErrorActionPreference = 'Stop'
$service = 'LibraLendsMySQL'
$base = Join-Path $InstallDir 'mysql'
$server = Join-Path $base 'bin\mysqld.exe'
$client = Join-Path $base 'bin\mysql.exe'
$schema = Join-Path $InstallDir 'database\schema.sql'
$store = Join-Path $env:ProgramData 'LibraLends'
$data = Join-Path $store 'mysql-data'
$ini = Join-Path $store 'my.ini'
$secrets = Join-Path $store 'admin'
$init = Join-Path $secrets 'initialize.sql'
$rootOptions = Join-Path $secrets 'root-client.ini'
$config = Join-Path $store 'database.properties'
$launcher = Join-Path $InstallDir 'app\LibraLends.cfg'
$registered = $false

function New-Password {
    $bytes = New-Object byte[] 32
    $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
    return ([BitConverter]::ToString($bytes)).Replace('-', '') + 'aA!1'
}
function Check-Exit([string]$operation) {
    if ($LASTEXITCODE -ne 0) { throw "$operation failed (exit $LASTEXITCODE)." }
}
function Write-Ascii([string]$path, [string]$value) {
    [IO.File]::WriteAllText($path, $value, [Text.Encoding]::ASCII)
}
try {
    if ($Mode -eq 'Uninstall') {
        $existing = Get-CimInstance Win32_Service -Filter "Name = 'LibraLendsMySQL'"
        if ($existing) {
            $expected = '"' + $server + '"'
            if (!$existing.PathName.StartsWith($expected, [StringComparison]::OrdinalIgnoreCase) -or
                $existing.PathName.IndexOf($ini, [StringComparison]::OrdinalIgnoreCase) -lt 0) {
                throw 'Service ownership could not be verified. No service was removed.'
            }
            Stop-Service $service -ErrorAction Stop
            (Get-Service $service).WaitForStatus('Stopped', [TimeSpan]::FromSeconds(30))
            & sc.exe delete $service | Out-Null
            Check-Exit 'Unregister dedicated service'
        }
        exit 0
    }
    if (Get-Service $service -ErrorAction SilentlyContinue) { throw 'Dedicated service already exists. Existing installation must be preserved.' }
    if (Test-Path $store) { throw 'Existing LibraLends data directory found. Refusing to overwrite it.' }
    if (Get-NetTCPConnection -LocalPort 3307 -State Listen -ErrorAction SilentlyContinue) { throw 'Port 3307 is already in use.' }
    if ($Mode -eq 'Preflight') {
        if (Test-Path $InstallDir) { throw 'Installation directory already exists. Refusing to overwrite it.' }
        exit 0
    }
    foreach ($file in @($server,$client,$schema,$launcher)) { if (!(Test-Path $file -PathType Leaf)) { throw "Missing file: $file" } }
    New-Item -ItemType Directory -Path $store | Out-Null
    # Only administrators, SYSTEM and the dedicated service identity can access server data.
    & icacls.exe $store /inheritance:r /grant:r '*S-1-5-32-544:(OI)(CI)F' '*S-1-5-18:(OI)(CI)F' '*S-1-5-19:(OI)(CI)RX' | Out-Null
    Check-Exit 'Protect server directory'
    New-Item -ItemType Directory -Path $data,$secrets | Out-Null
    & icacls.exe $data /grant:r '*S-1-5-19:(OI)(CI)M' | Out-Null
    Check-Exit 'Grant service data access'
    $rootPassword = New-Password
    $appPassword = New-Password
    $baseUnix = $base.Replace('\','/')
    $dataUnix = $data.Replace('\','/')
    $initUnix = $init.Replace('\','/')
    $settings = "[mysqld]`r`nbasedir=`"$baseUnix`"`r`ndatadir=`"$dataUnix`"`r`nport=3307`r`nbind-address=127.0.0.1`r`nmysqlx=0`r`n"
    Write-Ascii $ini $settings
    $ErrorActionPreference = 'Continue'
    & $server "--defaults-file=$ini" --initialize-insecure --console
    $ErrorActionPreference = 'Stop'
    Check-Exit 'Initialize MySQL'
    # Set the root password during startup, before normal client connections.
    Write-Ascii $init "ALTER USER 'root'@'localhost' IDENTIFIED BY '$rootPassword';`r`n"
    Write-Ascii $ini ($settings + "init-file=`"$initUnix`"`r`n")
    & $server --install $service "--defaults-file=$ini"
    Check-Exit 'Register MySQL service'
    $registered = $true
    & sc.exe config $service obj= 'NT AUTHORITY\LocalService' start= auto | Out-Null
    Check-Exit 'Configure service identity'
    Start-Service $service
    # Keep root credentials in an administrator-only file for recovery.
    Write-Ascii $rootOptions "[client]`r`nuser=root`r`npassword=$rootPassword`r`nhost=127.0.0.1`r`nport=3307`r`nprotocol=tcp`r`n"
    & icacls.exe $rootOptions /inheritance:r /grant:r '*S-1-5-32-544:F' '*S-1-5-18:F' | Out-Null
    Check-Exit 'Protect root credentials'
    $ready = $false
    for ($i=0; $i -lt 60; $i++) {
        $ErrorActionPreference = 'Continue'
        & $client "--defaults-file=$rootOptions" --connect-timeout=2 --batch --execute='SELECT 1' 2>$null | Out-Null
        $ErrorActionPreference = 'Stop'
        if ($LASTEXITCODE -eq 0) { $ready = $true; break }
        Start-Sleep -Seconds 1
    }
    if (!$ready) { throw 'MySQL did not become ready. Check the MySQL error log in the data directory.' }
    Write-Ascii $ini $settings
    Remove-Item -LiteralPath $init
    Get-Content -LiteralPath $schema -Raw | & $client "--defaults-file=$rootOptions" --batch
    Check-Exit 'Create LibraLends schema'
    $sql = "CREATE USER 'libralends_app'@'localhost' IDENTIFIED BY '$appPassword';`nGRANT SELECT, INSERT, UPDATE ON libralends.* TO 'libralends_app'@'localhost';`n"
    foreach ($table in @('student','author','book','book_author','book_copy')) {
        $sql += "GRANT DELETE ON libralends.$table TO 'libralends_app'@'localhost';`n"
    }
    $sql | & $client "--defaults-file=$rootOptions" --batch
    Check-Exit 'Create restricted application user'
    & icacls.exe $secrets /inheritance:r /grant:r '*S-1-5-32-544:(OI)(CI)F' '*S-1-5-18:(OI)(CI)F' | Out-Null
    Check-Exit 'Protect administrator directory'
    Write-Ascii $config "db.url=jdbc:mysql://127.0.0.1:3307/libralends`r`ndb.username=libralends_app`r`ndb.password=$appPassword`r`n"
    # All local users can use the desktop application, but not the server data or root credentials.
    & icacls.exe $store /grant:r '*S-1-5-32-545:RX' | Out-Null
    Check-Exit 'Allow access to configuration directory'
    & icacls.exe $config /inheritance:r /grant:r '*S-1-5-32-544:F' '*S-1-5-18:F' '*S-1-5-32-545:R' | Out-Null
    Check-Exit 'Protect application configuration'
    $cfg = [IO.File]::ReadAllText($launcher)
    if ($cfg -notmatch '(?m)^\[JavaOptions\]\r?$') { throw 'Launcher JavaOptions section missing.' }
    $option = 'java-options=-Dlibralends.config=' + $config.Replace('\','/')
    $cfg = $cfg.Replace("`r`n", "`n").Replace("[JavaOptions]`n", "[JavaOptions]`n$option`n")
    [IO.File]::WriteAllText($launcher, $cfg, (New-Object Text.UTF8Encoding($false)))
    Write-Host 'LibraLends database provisioning completed.' 
    exit 0
} catch {
    if ($registered) {
        Stop-Service $service -ErrorAction SilentlyContinue
        & sc.exe delete $service | Out-Null
    }
    Write-Error $_ -ErrorAction Continue
    # Never remove database files automatically, even after a failed setup.
    exit 1
}
