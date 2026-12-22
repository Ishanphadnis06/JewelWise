<#
.SYNOPSIS
    Consolidated Windows 11 startup and safe MySQL/Flyway recovery script for JewelWise.
.DESCRIPTION
    1. Validates Java 21+, Maven, MySQL CLI, and a local static file server (Python or Node).
    2. Checks ports 8080 (backend) and 5500 (frontend) and prevents duplicate JewelWise processes.
    3. Loads non-secret defaults from .env if present and prompts securely in memory for DB_PASSWORD if unset.
    4. Runs non-destructive MySQL preflight checks against the existing `jewelwise` database:
       - Preserves all 70+ products, orders, payments, users, and flyway_schema_history.
       - Never drops/resets tables or disables Flyway validation.
       - If a failed V2 row (version='2', success=0) is detected, confirms backup file + 70 products
         + all 10 Batch 1 columns exist before removing ONLY the failed V2 row (with confirmation or
         -AutoRecoverFailedV2) so Spring Boot + Flyway executes the repaired V2 and V3 migrations cleanly.
    5. Builds the Spring Boot JAR (unless -SkipBuild is used with an existing JAR), starts backend on :8080,
       waits for GET /api/health to report UP, starts static server for frontend/ on :5500, and prints runtime details.
#>
[CmdletBinding()]
param(
    [string]$ProjectRoot = "",
    [string]$BackupFile = "C:\Users\ASUS\Desktop\JewelWise-PreStartup-Backup\jewelwise-before-startup-20261220-191015.sql",
    [string]$DbHost = "127.0.0.1",
    [int]$DbPort = 3306,
    [string]$DbName = "jewelwise",
    [string]$DbUser = "root",
    [int]$BackendPort = 8080,
    [int]$FrontendPort = 5500,
    [switch]$AutoRecoverFailedV2,
    [switch]$SkipBuild
)

Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"

if ([string]::IsNullOrWhiteSpace($ProjectRoot)) {
    $ProjectRoot = Split-Path -Parent $PSScriptRoot
}
$ProjectRoot = (Resolve-Path $ProjectRoot).Path
$BackendDir = Join-Path $ProjectRoot "backend"
$FrontendDir = Join-Path $ProjectRoot "frontend"
$LogsDir = Join-Path $ProjectRoot ".runtime-logs"
$DefaultUploadDir = Join-Path $ProjectRoot "uploads\products"

function Write-Step([string]$Message) {
    Write-Host ""
    Write-Host "==> $Message" -ForegroundColor Cyan
}

function Write-Ok([string]$Message) {
    Write-Host "    [OK] $Message" -ForegroundColor Green
}

function Write-WarnLine([string]$Message) {
    Write-Host "    [WARN] $Message" -ForegroundColor Yellow
}

function Fail-Startup([string]$Message) {
    Write-Host ""
    Write-Host "[ERROR] $Message" -ForegroundColor Red
    exit 1
}

function Import-DotEnvIfPresent([string]$EnvPath) {
    if (-not (Test-Path $EnvPath)) {
        return
    }
    foreach ($rawLine in Get-Content -Path $EnvPath -Encoding UTF8) {
        $line = $rawLine.Trim()
        if ([string]::IsNullOrWhiteSpace($line) -or $line.StartsWith("#")) {
            continue
        }
        $eqIdx = $line.IndexOf("=")
        if ($eqIdx -lt 1) {
            continue
        }
        $key = $line.Substring(0, $eqIdx).Trim()
        $val = $line.Substring($eqIdx + 1).Trim()
        if (($val.StartsWith('"') -and $val.EndsWith('"') -and $val.Length -ge 2) -or
            ($val.StartsWith("'") -and $val.EndsWith("'") -and $val.Length -ge 2)) {
            $val = $val.Substring(1, $val.Length - 2)
        }
        $existing = [Environment]::GetEnvironmentVariable($key, "Process")
        if ([string]::IsNullOrWhiteSpace($existing)) {
            [Environment]::SetEnvironmentVariable($key, $val, "Process")
        }
    }
}

function Test-TcpPortOpen([string]$TargetHost, [int]$Port) {
    $client = New-Object System.Net.Sockets.TcpClient
    try {
        $async = $client.BeginConnect($TargetHost, $Port, $null, $null)
        if ($async.AsyncWaitHandle.WaitOne(400, $false)) {
            $client.EndConnect($async)
            return $true
        }
        return $false
    } catch {
        return $false
    } finally {
        $client.Close()
    }
}

function Invoke-MySqlQuery([string]$Sql, [switch]$RawNoHeaders) {
    $args = @("-h", $DbHost, "-P", "$DbPort", "-u", $DbUser, "--default-character-set=utf8mb4")
    if ($RawNoHeaders) {
        $args += @("-N", "-B")
    }
    $args += @($DbName, "-e", $Sql)
    $output = & mysql @args 2>&1
    if ($LASTEXITCODE -ne 0) {
        throw "MySQL command failed: $($output -join ' ')"
    }
    return $output
}

function Stop-TrackedProcessIfRunning([string]$PidFile, [string]$Label) {
    if (-not (Test-Path $PidFile)) {
        return
    }
    $pidText = (Get-Content -Path $PidFile -ErrorAction SilentlyContinue | Select-Object -First 1)
    if ($pidText -match '^\d+$') {
        $procId = [int]$pidText
        $proc = Get-Process -Id $procId -ErrorAction SilentlyContinue
        if ($null -ne $proc) {
            Write-WarnLine "Stopping previously tracked $Label process (PID $procId)..."
            Stop-Process -Id $procId -Force -ErrorAction SilentlyContinue
            Start-Sleep -Milliseconds 800
        }
    }
    Remove-Item -Path $PidFile -Force -ErrorAction SilentlyContinue
}

# 1. Validate project structure
Write-Step "Checking JewelWise project directories"
if (-not (Test-Path (Join-Path $BackendDir "pom.xml"))) {
    Fail-Startup "backend/pom.xml not found under ProjectRoot '$ProjectRoot'."
}
if (-not (Test-Path (Join-Path $FrontendDir "index.html"))) {
    Fail-Startup "frontend/index.html not found under ProjectRoot '$ProjectRoot'."
}
New-Item -ItemType Directory -Path $LogsDir -Force | Out-Null
Write-Ok "ProjectRoot: $ProjectRoot"

$restoreImgScript = Join-Path $PSScriptRoot "restore-catalogue-images.ps1"
if (Test-Path $restoreImgScript) {
    & $restoreImgScript -ProjectRoot $ProjectRoot
}

# 2. Validate required local tools
Write-Step "Checking required toolchain (Java 21+, Maven, MySQL CLI, static HTTP server)"
$javaCmd = Get-Command java -ErrorAction SilentlyContinue
if (-not $javaCmd) { Fail-Startup "Java was not found on PATH. Install Java 21 LTS and reopen terminal." }
$javaVersionOut = (& java -version 2>&1) -join "`n"
if ($javaVersionOut -match '"(\d+)') {
    $majorJava = [int]$Matches[1]
    if ($majorJava -lt 21) {
        Fail-Startup "Java $majorJava detected. Java 21 or newer is required."
    }
    Write-Ok "Java $majorJava detected."
} else {
    Write-WarnLine "Could not parse Java major version from: $javaVersionOut"
}

$mvnCmd = Get-Command mvn -ErrorAction SilentlyContinue
if (-not $mvnCmd) { Fail-Startup "Maven (mvn) was not found on PATH." }
Write-Ok "Maven found: $($mvnCmd.Source)"

$mysqlCmd = Get-Command mysql -ErrorAction SilentlyContinue
if (-not $mysqlCmd) { Fail-Startup "MySQL CLI (mysql) was not found on PATH." }
Write-Ok "MySQL CLI found: $($mysqlCmd.Source)"

$staticServerKind = $null
$pythonCmd = Get-Command python -ErrorAction SilentlyContinue
$pyLauncherCmd = Get-Command py -ErrorAction SilentlyContinue
$nodeCmd = Get-Command node -ErrorAction SilentlyContinue
if ($pythonCmd) {
    $staticServerKind = "python"
    Write-Ok "Static HTTP server runtime: python ($($pythonCmd.Source))"
} elseif ($pyLauncherCmd) {
    $staticServerKind = "py"
    Write-Ok "Static HTTP server runtime: py ($($pyLauncherCmd.Source))"
} elseif ($nodeCmd) {
    $staticServerKind = "node"
    Write-Ok "Static HTTP server runtime: node ($($nodeCmd.Source))"
} else {
    Fail-Startup "Neither Python nor Node.js was found on PATH to serve frontend/ cleanly on port $FrontendPort."
}

# 3. Load optional .env defaults cleanly without committing secrets
Import-DotEnvIfPresent (Join-Path $ProjectRoot ".env")

if (-not [string]::IsNullOrWhiteSpace($env:DB_USERNAME)) { $DbUser = $env:DB_USERNAME }
if ([string]::IsNullOrWhiteSpace($env:DB_URL)) {
    $env:DB_URL = "jdbc:mysql://${DbHost}:${DbPort}/${DbName}?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Kolkata&characterEncoding=UTF-8"
}
if ([string]::IsNullOrWhiteSpace($env:DB_USERNAME)) {
    $env:DB_USERNAME = $DbUser
}
if ([string]::IsNullOrWhiteSpace($env:SERVER_PORT)) {
    $env:SERVER_PORT = "$BackendPort"
}
if ([string]::IsNullOrWhiteSpace($env:FLYWAY_ENABLED)) { $env:FLYWAY_ENABLED = "true" }
if ([string]::IsNullOrWhiteSpace($env:FLYWAY_BASELINE_ON_MIGRATE)) { $env:FLYWAY_BASELINE_ON_MIGRATE = "false" }
if ([string]::IsNullOrWhiteSpace($env:FLYWAY_BASELINE_VERSION)) { $env:FLYWAY_BASELINE_VERSION = "0" }
if ([string]::IsNullOrWhiteSpace($env:APP_SCHEMA_VERIFY_ONLY)) { $env:APP_SCHEMA_VERIFY_ONLY = "true" }
if ([string]::IsNullOrWhiteSpace($env:APP_CORS_ALLOWED_ORIGINS)) {
    $env:APP_CORS_ALLOWED_ORIGINS = "http://localhost:${FrontendPort},http://127.0.0.1:${FrontendPort}"
}
if ([string]::IsNullOrWhiteSpace($env:JEWELWISE_STORAGE_MODE)) { $env:JEWELWISE_STORAGE_MODE = "filesystem" }
if ([string]::IsNullOrWhiteSpace($env:JEWELWISE_UPLOAD_DIR)) { $env:JEWELWISE_UPLOAD_DIR = $DefaultUploadDir }

if ([string]::IsNullOrWhiteSpace($env:DB_PASSWORD) -or $env:DB_PASSWORD -eq "CHANGE_ME_MYSQL_PASSWORD") {
    $securePw = Read-Host -Prompt "Enter MySQL password for user '$DbUser' on ${DbHost}:${DbPort}" -AsSecureString
    $bstr = [System.Runtime.InteropServices.Marshal]::SecureStringToBSTR($securePw)
    try {
        $env:DB_PASSWORD = [System.Runtime.InteropServices.Marshal]::PtrToStringAuto($bstr)
    } finally {
        [System.Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr)
    }
}
if ([string]::IsNullOrWhiteSpace($env:DB_PASSWORD)) {
    Fail-Startup "MySQL password cannot be empty."
}
$env:MYSQL_PWD = $env:DB_PASSWORD

# 4. Prevent duplicate processes & verify ports + upload directory
Write-Step "Checking ports $BackendPort / $FrontendPort and upload directory writability"
$backendPidFile = Join-Path $LogsDir "backend.pid"
$frontendPidFile = Join-Path $LogsDir "frontend.pid"

Stop-TrackedProcessIfRunning -PidFile $backendPidFile -Label "backend"
Stop-TrackedProcessIfRunning -PidFile $frontendPidFile -Label "frontend"

if (Test-TcpPortOpen -TargetHost "127.0.0.1" -Port $BackendPort) {
    Fail-Startup "Port $BackendPort is already in use by another process. Free port $BackendPort or pass -BackendPort."
}
if (Test-TcpPortOpen -TargetHost "127.0.0.1" -Port $FrontendPort) {
    Fail-Startup "Port $FrontendPort is already in use by another process. Free port $FrontendPort or pass -FrontendPort."
}

New-Item -ItemType Directory -Path $env:JEWELWISE_UPLOAD_DIR -Force | Out-Null
$probeFile = Join-Path $env:JEWELWISE_UPLOAD_DIR ".write_test_$([guid]::NewGuid().ToString('N')).tmp"
Set-Content -Path $probeFile -Value "ok" -Encoding ASCII
Remove-Item -Path $probeFile -Force
Write-Ok "Upload directory writable: $($env:JEWELWISE_UPLOAD_DIR)"

# 5. MySQL Preflight & Safe Flyway Failed-V2 Recovery
Write-Step "Inspecting MySQL database '$DbName' and Flyway history (read-only)"
try {
    $dbExistsRaw = & mysql -h $DbHost -P $DbPort -u $DbUser -N -B -e "SELECT SCHEMA_NAME FROM INFORMATION_SCHEMA.SCHEMATA WHERE SCHEMA_NAME = '$DbName';" 2>&1
    if ($LASTEXITCODE -ne 0 -or ([string]$dbExistsRaw).Trim() -ne $DbName) {
        Fail-Startup "Database '$DbName' not found or MySQL unreachable: $dbExistsRaw"
    }
    Write-Ok "Connected to MySQL database '$DbName'."

    $productCountText = ([string](Invoke-MySqlQuery -Sql "SELECT COUNT(*) FROM products;" -RawNoHeaders)).Trim()
    $productCount = [int]$productCountText
    if ($productCount -lt 70) {
        Fail-Startup "Expected at least 70 products in '$DbName', found $productCount. Restore from backup '$BackupFile' before proceeding."
    }
    Write-Ok "Existing products preserved: $productCount rows."

    $flywayExistsText = ([string](Invoke-MySqlQuery -Sql "SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flyway_schema_history';" -RawNoHeaders)).Trim()
    if ([int]$flywayExistsText -gt 0) {
        Write-Host "    Current flyway_schema_history:" -ForegroundColor DarkGray
        Invoke-MySqlQuery -Sql "SELECT installed_rank, version, description, success, installed_on FROM flyway_schema_history ORDER BY installed_rank;" | ForEach-Object {
            Write-Host "      $_" -ForegroundColor DarkGray
        }

        $failedV2CountText = ([string](Invoke-MySqlQuery -Sql "SELECT COUNT(*) FROM flyway_schema_history WHERE version = '2' AND success = 0;" -RawNoHeaders)).Trim()
        if ([int]$failedV2CountText -gt 0) {
            Write-WarnLine "Detected failed Flyway migration row: version = '2', success = 0."
            if (-not (Test-Path $BackupFile)) {
                Fail-Startup "Pre-recovery backup file was not found at '$BackupFile'. Create/verify backup first before removing the failed V2 row."
            }
            $backupSize = (Get-Item $BackupFile).Length
            if ($backupSize -le 0) {
                Fail-Startup "Backup file '$BackupFile' is empty ($backupSize bytes). Aborting recovery."
            }
            Write-Ok "Verified pre-startup backup exists: $BackupFile ($backupSize bytes)."

            $batch1ColsText = ([string](Invoke-MySqlQuery -Sql "SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'products' AND COLUMN_NAME IN ('colour','purity_karatage','is_gold','design_details','dimensions','weight','style_characteristics','care_instructions','collection_tag','illustrative_specification');" -RawNoHeaders)).Trim()
            if ([int]$batch1ColsText -ne 10) {
                Fail-Startup "Expected 10 Batch 1 columns on products, found $batch1ColsText. Aborting automatic recovery; inspect database manually."
            }
            Write-Ok "Verified all 10 Batch 1 columns exist on 'products'."

            $otherFailuresText = ([string](Invoke-MySqlQuery -Sql "SELECT COUNT(*) FROM flyway_schema_history WHERE success = 0 AND version <> '2';" -RawNoHeaders)).Trim()
            if ([int]$otherFailuresText -gt 0) {
                Fail-Startup "Detected additional failed Flyway rows outside version 2. Inspect flyway_schema_history manually."
            }

            $proceedRecovery = $false
            if ($AutoRecoverFailedV2) {
                $proceedRecovery = $true
            } else {
                $answer = Read-Host "Remove ONLY the failed V2 row (version='2', success=0) so repaired V2 & V3 execute cleanly? [Y/N]"
                $proceedRecovery = ($answer -match '^[Yy]')
            }

            if (-not $proceedRecovery) {
                Fail-Startup "Recovery declined by operator. Run database/migrations/recover_failed_v2_flyway.sql or rerun with -AutoRecoverFailedV2."
            }

            Invoke-MySqlQuery -Sql "DELETE FROM flyway_schema_history WHERE version = '2' AND success = 0;" | Out-Null
            Write-Ok "Removed ONLY failed V2 row (success=0); V0 Baseline, V1, and all 70 products remain untouched."
        }
    } else {
        Write-WarnLine "flyway_schema_history does not exist yet on '$DbName'."
        if ($env:FLYWAY_BASELINE_ON_MIGRATE -ne "true") {
            Write-WarnLine "Existing products ($productCount) present without flyway_schema_history -> setting FLYWAY_BASELINE_ON_MIGRATE=true, FLYWAY_BASELINE_VERSION=0 for this startup."
            $env:FLYWAY_BASELINE_ON_MIGRATE = "true"
            $env:FLYWAY_BASELINE_VERSION = "0"
        }
    }
} finally {
    Remove-Item Env:MYSQL_PWD -ErrorAction SilentlyContinue
}

# 6. Build & start Spring Boot backend
Write-Step "Building & starting JewelWise Spring Boot backend on port $BackendPort"
$targetDir = Join-Path $BackendDir "target"
$jarFile = $null
if ($SkipBuild -and (Test-Path $targetDir)) {
    $jarFile = Get-ChildItem -Path $targetDir -Filter "jewelwise-backend-*.jar" |
        Where-Object { $_.Name -notmatch '\.original$' } |
        Sort-Object LastWriteTime -Descending |
        Select-Object -First 1
}

if ($null -eq $jarFile) {
    Write-Host "    Running: mvn -f `"$BackendDir\pom.xml`" -B package -DskipTests" -ForegroundColor DarkGray
    & mvn -f (Join-Path $BackendDir "pom.xml") -B package -DskipTests
    if ($LASTEXITCODE -ne 0) {
        Fail-Startup "Maven package build failed (exit code $LASTEXITCODE)."
    }
    $jarFile = Get-ChildItem -Path $targetDir -Filter "jewelwise-backend-*.jar" |
        Where-Object { $_.Name -notmatch '\.original$' } |
        Sort-Object LastWriteTime -Descending |
        Select-Object -First 1
    if ($null -eq $jarFile) {
        Fail-Startup "Packaged jewelwise-backend-*.jar was not found in '$targetDir'."
    }
}
Write-Ok "Using backend JAR: $($jarFile.FullName)"

$backendOutLog = Join-Path $LogsDir "backend.out.log"
$backendErrLog = Join-Path $LogsDir "backend.err.log"
Remove-Item -Path $backendOutLog, $backendErrLog -Force -ErrorAction SilentlyContinue

$backendProc = Start-Process -FilePath "java" `
    -ArgumentList @("-jar", $jarFile.FullName, "--server.port=$BackendPort") `
    -WorkingDirectory $ProjectRoot `
    -RedirectStandardOutput $backendOutLog `
    -RedirectStandardError $backendErrLog `
    -PassThru

Set-Content -Path $backendPidFile -Value $backendProc.Id -Encoding ASCII
Write-Host "    Backend started (PID $($backendProc.Id)). Waiting for /api/health..." -ForegroundColor DarkGray

$healthUrl = "http://127.0.0.1:${BackendPort}/api/health"
$backendHealthy = $false
$deadline = (Get-Date).AddSeconds(90)

while ((Get-Date) -lt $deadline) {
    if ($backendProc.HasExited) {
        Write-Host ""
        Write-Host "--- Backend stdout tail ---" -ForegroundColor Yellow
        if (Test-Path $backendOutLog) { Get-Content $backendOutLog -Tail 60 }
        Write-Host "--- Backend stderr tail ---" -ForegroundColor Yellow
        if (Test-Path $backendErrLog) { Get-Content $backendErrLog -Tail 60 }
        Remove-Item -Path $backendPidFile -Force -ErrorAction SilentlyContinue
        Fail-Startup "Backend process exited prematurely with code $($backendProc.ExitCode)."
    }
    try {
        $resp = Invoke-RestMethod -Uri $healthUrl -Method Get -TimeoutSec 3
        if ($resp.status -eq "UP") {
            $backendHealthy = $true
            Write-Ok "Backend health UP ($healthUrl) â€” availableProducts: $($resp.availableProducts)"
            break
        }
    } catch {
        # Still starting
    }
    Start-Sleep -Seconds 2
}

if (-not $backendHealthy) {
    Stop-Process -Id $backendProc.Id -Force -ErrorAction SilentlyContinue
    Remove-Item -Path $backendPidFile -Force -ErrorAction SilentlyContinue
    Write-Host "--- Backend stdout tail ---" -ForegroundColor Yellow
    if (Test-Path $backendOutLog) { Get-Content $backendOutLog -Tail 60 }
    Write-Host "--- Backend stderr tail ---" -ForegroundColor Yellow
    if (Test-Path $backendErrLog) { Get-Content $backendErrLog -Tail 60 }
    Fail-Startup "Backend did not report UP on $healthUrl within 90 seconds."
}

# 7. Start static server for frontend/ on port 5500
Write-Step "Starting frontend static server for '$FrontendDir' on port $FrontendPort"
$frontendOutLog = Join-Path $LogsDir "frontend.out.log"
$frontendErrLog = Join-Path $LogsDir "frontend.err.log"
Remove-Item -Path $frontendOutLog, $frontendErrLog -Force -ErrorAction SilentlyContinue

if ($staticServerKind -eq "python") {
    $frontendProc = Start-Process -FilePath "python" `
        -ArgumentList @("-m", "http.server", "$FrontendPort", "--bind", "127.0.0.1") `
        -WorkingDirectory $FrontendDir `
        -RedirectStandardOutput $frontendOutLog `
        -RedirectStandardError $frontendErrLog `
        -PassThru
} elseif ($staticServerKind -eq "py") {
    $frontendProc = Start-Process -FilePath "py" `
        -ArgumentList @("-3", "-m", "http.server", "$FrontendPort", "--bind", "127.0.0.1") `
        -WorkingDirectory $FrontendDir `
        -RedirectStandardOutput $frontendOutLog `
        -RedirectStandardError $frontendErrLog `
        -PassThru
} else {
    $pythonPath = (Get-Command python -ErrorAction Stop).Source
    $frontendProc = Start-Process -FilePath $pythonPath `
        -ArgumentList @("-m", "http.server", "$FrontendPort", "--bind", "127.0.0.1") `
        -WorkingDirectory $FrontendDir `
        -RedirectStandardOutput $frontendOutLog `
        -RedirectStandardError $frontendErrLog `
        -PassThru
}

Set-Content -Path $frontendPidFile -Value $frontendProc.Id -Encoding ASCII

$frontendOk = $false
for ($i = 0; $i -lt 15; $i++) {
    if ($frontendProc.HasExited) {
        Fail-Startup "Frontend server exited unexpectedly (see $frontendErrLog)."
    }
    try {
        $fResp = Invoke-WebRequest -Uri "http://127.0.0.1:${FrontendPort}/index.html" -UseBasicParsing -TimeoutSec 2
        if ($fResp.StatusCode -eq 200) {
            $frontendOk = $true
            break
        }
    } catch {
        Start-Sleep -Milliseconds 500
    }
}

if (-not $frontendOk) {
    Stop-Process -Id $frontendProc.Id -Force -ErrorAction SilentlyContinue
    Fail-Startup "Frontend server did not respond on http://127.0.0.1:${FrontendPort}/index.html."
}
Write-Ok "Frontend server running (PID $($frontendProc.Id))."

# 8. Summary
Write-Host ""
Write-Host "============================================================" -ForegroundColor Green
Write-Host " JewelWise Local Environment Ready" -ForegroundColor Green
Write-Host "============================================================" -ForegroundColor Green
Write-Host " Storefront : http://localhost:${FrontendPort}/index.html"
Write-Host " Catalogue  : http://localhost:${FrontendPort}/shop.html"
Write-Host " Admin      : http://localhost:${FrontendPort}/admin.html"
Write-Host " API Health : http://localhost:${BackendPort}/api/health"
Write-Host " Backend PID: $($backendProc.Id)  (logs: $backendOutLog)"
Write-Host " FrontendPID: $($frontendProc.Id)  (logs: $frontendOutLog)"
Write-Host " Stop both  : Stop-Process -Id $($backendProc.Id),$($frontendProc.Id)"
Write-Host " Verify app : .\scripts\verify-jewelwise.ps1"
Write-Host "============================================================" -ForegroundColor Green

