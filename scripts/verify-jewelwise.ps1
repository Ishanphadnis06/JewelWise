<#
.SYNOPSIS
    Consolidated end-to-end verification script for JewelWise (Windows 11 + PowerShell 5.1/7+).
.DESCRIPTION
    Executes static hygiene checks, Maven H2 tests/packaging, Node frontend unit tests (when Node is present),
    MySQL Flyway history and schema checks, and live HTTP API/frontend endpoint checks with clean PASS/FAIL reporting.
#>
[CmdletBinding()]
param(
    [string]$ProjectRoot = "",
    [string]$DbHost = "127.0.0.1",
    [int]$DbPort = 3306,
    [string]$DbName = "jewelwise",
    [string]$DbUser = "root",
    [string]$BackendBaseUrl = "http://localhost:8080",
    [string]$FrontendBaseUrl = "http://localhost:5500",
    [switch]$SkipMaven,
    [switch]$SkipMySql
)

Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"

if ([string]::IsNullOrWhiteSpace($ProjectRoot)) {
    $ProjectRoot = Split-Path -Parent $PSScriptRoot
}
$ProjectRoot = (Resolve-Path $ProjectRoot).Path
$BackendDir = Join-Path $ProjectRoot "backend"
$FrontendDir = Join-Path $ProjectRoot "frontend"

$results = New-Object System.Collections.Generic.List[object]

function Record-Check([string]$Name, [string]$Status, [string]$Details) {
    $results.Add([PSCustomObject]@{
        Check   = $Name
        Status  = $Status
        Details = $Details
    })
    $color = switch ($Status) {
        "PASS" { "Green" }
        "SKIP" { "Yellow" }
        default { "Red" }
    }
    Write-Host ("[{0}] {1} — {2}" -f $Status, $Name, $Details) -ForegroundColor $color
}

function Run-Check([string]$Name, [scriptblock]$Action) {
    try {
        $msg = & $Action
        if ([string]::IsNullOrWhiteSpace($msg)) { $msg = "OK" }
        Record-Check -Name $Name -Status "PASS" -Details $msg
    } catch {
        Record-Check -Name $Name -Status "FAIL" -Details $_.Exception.Message
    }
}

Write-Host "=== JewelWise Verification Suite ===" -ForegroundColor Cyan
Write-Host "ProjectRoot : $ProjectRoot"
Write-Host "BackendURL  : $BackendBaseUrl"
Write-Host "FrontendURL : $FrontendBaseUrl"
Write-Host ""

# 1. Secret & config hygiene checks
Run-Check "Repo hygiene (.env / application.properties absent)" {
    if (Test-Path (Join-Path $ProjectRoot ".env")) {
        throw ".env exists inside project root — keep secrets outside packaged source."
    }
    if (Test-Path (Join-Path $BackendDir "src\main\resources\application.properties")) {
        throw "application.properties exists; only application.yml / application.properties.example belong in source."
    }
    "No plaintext .env or application.properties found"
}

Run-Check "Frontend 9 HTML pages script order & zero inline styles" {
    $htmlFiles = Get-ChildItem -Path $FrontendDir -Filter "*.html" | Sort-Object Name
    if ($htmlFiles.Count -ne 9) {
        throw "Expected 9 HTML files in frontend/, found $($htmlFiles.Count)"
    }
    foreach ($f in $htmlFiles) {
        $txt = Get-Content -Path $f.FullName -Raw -Encoding UTF8
        $iEnv = $txt.IndexOf('<script src="env-config.js"></script>')
        $iCfg = $txt.IndexOf('<script src="config.js"></script>')
        if ($iEnv -lt 0 -or $iCfg -lt 0 -or $iEnv -gt $iCfg) {
            throw "$($f.Name) has invalid env-config.js / config.js order"
        }
        if ($txt -match '(?i)\sstyle="') {
            throw "$($f.Name) contains disallowed inline style attribute"
        }
    }
    "Verified 9 HTML pages"
}

# 2. Maven build & H2 test suite
if ($SkipMaven) {
    Record-Check -Name "Maven backend test & package" -Status "SKIP" -Details "Skipped via -SkipMaven"
} else {
    Run-Check "Maven test & JAR package" {
        & mvn -f (Join-Path $BackendDir "pom.xml") -B test | Out-Null
        if ($LASTEXITCODE -ne 0) { throw "mvn test exited with $LASTEXITCODE" }
        & mvn -f (Join-Path $BackendDir "pom.xml") -B package -DskipTests | Out-Null
        if ($LASTEXITCODE -ne 0) { throw "mvn package exited with $LASTEXITCODE" }
        "All Maven H2 tests passed and JAR packaged"
    }
}

# 3. Frontend Node syntax & test suites
$nodeCmd = Get-Command node -ErrorAction SilentlyContinue
if (-not $nodeCmd) {
    Record-Check -Name "Frontend Node.js syntax & unit suites" -Status "SKIP" -Details "node executable not installed on PATH"
} else {
    Run-Check "Frontend JS syntax checks (node --check)" {
        $jsFiles = @()
        $jsFiles += Get-ChildItem -Path $FrontendDir -Filter "*.js"
        $jsFiles += Get-ChildItem -Path (Join-Path $FrontendDir "test") -Filter "*.js"
        foreach ($jf in $jsFiles) {
            & node --check $jf.FullName
            if ($LASTEXITCODE -ne 0) { throw "Syntax check failed for $($jf.Name)" }
        }
        "Checked $($jsFiles.Count) JS files"
    }

    Run-Check "Frontend unit test suites (frontend/test/*.test.js)" {
        $testFiles = Get-ChildItem -Path (Join-Path $FrontendDir "test") -Filter "*.test.js" | Sort-Object Name
        foreach ($tf in $testFiles) {
            $out = & node $tf.FullName 2>&1
            if ($LASTEXITCODE -ne 0) {
                throw "$($tf.Name) failed: $($out -join ' ')"
            }
        }
        "All $($testFiles.Count) Node test suites passed"
    }
}

# 4. Live MySQL Flyway & schema checks
if ($SkipMySql) {
    Record-Check -Name "MySQL live Flyway & schema checks" -Status "SKIP" -Details "Skipped via -SkipMySql"
} else {
    $mysqlCmd = Get-Command mysql -ErrorAction SilentlyContinue
    if (-not $mysqlCmd) {
        Record-Check -Name "MySQL live Flyway & schema checks" -Status "FAIL" -Details "mysql CLI not found on PATH"
    } else {
        if ([string]::IsNullOrWhiteSpace($env:DB_PASSWORD)) {
            $sec = Read-Host -Prompt "Enter MySQL password for '$DbUser' on ${DbHost}:${DbPort}" -AsSecureString
            $bstr = [System.Runtime.InteropServices.Marshal]::SecureStringToBSTR($sec)
            try { $env:DB_PASSWORD = [System.Runtime.InteropServices.Marshal]::PtrToStringAuto($bstr) }
            finally { [System.Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr) }
        }
        $env:MYSQL_PWD = $env:DB_PASSWORD
        try {
            Run-Check "MySQL Flyway history V0..V3 succeeded & zero failed rows" {
                $failedCount = [int](([string](& mysql -h $DbHost -P $DbPort -u $DbUser -N -B $DbName -e "SELECT COUNT(*) FROM flyway_schema_history WHERE success = 0;")).Trim())
                if ($failedCount -ne 0) { throw "Found $failedCount failed rows in flyway_schema_history" }
                $v3Count = [int](([string](& mysql -h $DbHost -P $DbPort -u $DbUser -N -B $DbName -e "SELECT COUNT(*) FROM flyway_schema_history WHERE version IN ('1','2','3') AND success = 1;")).Trim())
                if ($v3Count -lt 3) { throw "Expected V1, V2, V3 with success=1, found $v3Count" }
                "V1, V2, V3 all succeeded cleanly; 0 failed migrations"
            }

            Run-Check "MySQL 17 tables, additive columns & 70+ products preserved" {
                $tableCount = [int](([string](& mysql -h $DbHost -P $DbPort -u $DbUser -N -B $DbName -e "SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME IN ('categories','materials','outfits','usage_types','products','product_materials','product_outfits','product_usage_types','carts','cart_items','orders','order_items','payments','users','user_sessions','order_status_history','notifications');")).Trim())
                if ($tableCount -ne 17) { throw "Expected 17 JewelWise tables, found $tableCount" }
                $prodCount = [int](([string](& mysql -h $DbHost -P $DbPort -u $DbUser -N -B $DbName -e "SELECT COUNT(*) FROM products;")).Trim())
                if ($prodCount -lt 70) { throw "Expected >= 70 products, found $prodCount" }
                $colCount = [int](([string](& mysql -h $DbHost -P $DbPort -u $DbUser -N -B $DbName -e "SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND ((TABLE_NAME='products' AND COLUMN_NAME IN ('colour','purity_karatage','is_gold','design_details','dimensions','weight','style_characteristics','care_instructions','collection_tag','illustrative_specification','stock_quantity')) OR (TABLE_NAME='orders' AND COLUMN_NAME IN ('user_id','tracking_note','updated_by')));")).Trim())
                if ($colCount -ne 14) { throw "Expected 14 additive columns across products+orders, found $colCount" }
                "17 tables, 14 additive columns, $prodCount products present"
            }
        } finally {
            Remove-Item Env:MYSQL_PWD -ErrorAction SilentlyContinue
        }
    }
}

# 5. Live Backend & Frontend API Verification
Run-Check "GET /api/health returns UP with >= 70 available products" {
    $health = Invoke-RestMethod -Uri "$BackendBaseUrl/api/health" -Method Get -TimeoutSec 5
    if ($health.status -ne "UP") { throw "Health status was '$($health.status)'" }
    if ([int]$health.availableProducts -lt 70) { throw "availableProducts=$($health.availableProducts) (< 70)" }
    "status=UP, availableProducts=$($health.availableProducts)"
}

Run-Check "GET /api/products & /api/products/meta return full catalogue" {
    $prods = Invoke-RestMethod -Uri "$BackendBaseUrl/api/products" -Method Get -TimeoutSec 10
    if ($prods.Count -lt 70) { throw "Expected >= 70 products from /api/products, got $($prods.Count)" }
    $meta = Invoke-RestMethod -Uri "$BackendBaseUrl/api/products/meta" -Method Get -TimeoutSec 5
    if (-not $meta.categories -or $meta.categories.Count -lt 1) { throw "/api/products/meta missing categories" }
    "Returned $($prods.Count) products and $($meta.categories.Count) categories"
}

Run-Check "GET /api/auth/me & /api/auth/bootstrap-status" {
    $me = Invoke-RestMethod -Uri "$BackendBaseUrl/api/auth/me" -Method Get -TimeoutSec 5
    if ($null -eq $me.authenticated) { throw "/api/auth/me missing authenticated field" }
    $boot = Invoke-RestMethod -Uri "$BackendBaseUrl/api/auth/bootstrap-status" -Method Get -TimeoutSec 5
    if ($null -eq $boot.adminConfigured) { throw "/api/auth/bootstrap-status missing adminConfigured field" }
    "auth/me authenticated=$($me.authenticated), adminConfigured=$($boot.adminConfigured)"
}

Run-Check "Unauthenticated RBAC protections return HTTP 401" {
    foreach ($protected in @("/api/admin/stats", "/api/orders/my")) {
        $code = 0
        try {
            Invoke-WebRequest -Uri "$BackendBaseUrl$protected" -UseBasicParsing -TimeoutSec 5 | Out-Null
            $code = 200
        } catch {
            if ($_.Exception.Response) {
                $code = [int]$_.Exception.Response.StatusCode
            }
        }
        if ($code -ne 401) {
            throw "Expected HTTP 401 for unauthenticated $protected, got $code"
        }
    }
    "/api/admin/stats and /api/orders/my returned 401 cleanly"
}

Run-Check "Temporary Cart add/read/cleanup flow succeeds" {
    $token = "verify-" + [guid]::NewGuid().ToString("N")
    $body = @{ cartToken = $token; productId = "RIN-001"; quantity = 1 } | ConvertTo-Json
    try {
        $added = Invoke-RestMethod -Uri "$BackendBaseUrl/api/cart/items" -Method Post -ContentType "application/json" -Body $body -TimeoutSec 5
        if (-not $added.items -or $added.items.Count -lt 1) { throw "Cart add did not return item" }
        $fetched = Invoke-RestMethod -Uri "$BackendBaseUrl/api/cart?token=$token" -Method Get -TimeoutSec 5
        if (-not $fetched.items -or $fetched.items.Count -lt 1) { throw "Cart fetch did not return added item" }
    } finally {
        try { Invoke-RestMethod -Uri "$BackendBaseUrl/api/cart?token=$token" -Method Delete -TimeoutSec 5 | Out-Null } catch {}
    }
    "Cart add/read/delete roundtrip succeeded"
}

Run-Check "POST /api/chat returns product recommendation reply" {
    $chatBody = @{ message = "Show me gold rings under 30000" } | ConvertTo-Json
    $chatResp = Invoke-RestMethod -Uri "$BackendBaseUrl/api/chat" -Method Post -ContentType "application/json" -Body $chatBody -TimeoutSec 15
    if ([string]::IsNullOrWhiteSpace($chatResp.reply)) { throw "Empty reply from /api/chat" }
    "Chatbot replied (mode=$($chatResp.mode), products=$($chatResp.products.Count))"
}

Run-Check "Frontend pages (all 9 HTML + config.js) return HTTP 200 on $FrontendBaseUrl" {
    $pages = @("index.html","shop.html","recommend.html","about.html","cart.html","checkout.html","success.html","account.html","admin.html","config.js","env-config.js")
    foreach ($p in $pages) {
        $r = Invoke-WebRequest -Uri "$FrontendBaseUrl/$p" -UseBasicParsing -TimeoutSec 5
        if ($r.StatusCode -ne 200) { throw "$FrontendBaseUrl/$p returned HTTP $($r.StatusCode)" }
    }
    "All 9 HTML pages + config.js + env-config.js served with HTTP 200"
}

Write-Host ""
Write-Host "=== Verification Summary ===" -ForegroundColor Cyan
$results | Format-Table -AutoSize

$failCount = ($results | Where-Object { $_.Status -eq "FAIL" }).Count
if ($failCount -gt 0) {
    Write-Host "$failCount verification check(s) FAILED." -ForegroundColor Red
    exit 1
}
Write-Host "All executed verification checks PASSED cleanly." -ForegroundColor Green
exit 0
