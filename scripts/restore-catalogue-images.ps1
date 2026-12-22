<#
.SYNOPSIS
    Audits frontend/assets/products against image-manifest.json and restores any missing JPGs from existing local JewelWise folders.
.DESCRIPTION
    Never invents or substitutes unrelated images. For each of the 70 products in image-manifest.json:
    - Verifies whether frontend\assets\products\<imageFilename> exists and is non-empty.
    - If missing and sibling JewelWise folders exist on the local machine (e.g. Desktop\JewelWise*\frontend\assets\products),
      copies exact matching filenames safely without overwriting existing files.
    - Prints a concise audit of present vs. missing files and exits 0 (or non-zero when -FailOnMissing is specified).
#>
[CmdletBinding()]
param(
    [string]$ProjectRoot = "",
    [string[]]$ExtraSearchDirs = @(),
    [switch]$FailOnMissing
)

Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"

if ([string]::IsNullOrWhiteSpace($ProjectRoot)) {
    $ProjectRoot = Split-Path -Parent $PSScriptRoot
}
$ProjectRoot = (Resolve-Path $ProjectRoot).Path
$ProductsDir = Join-Path $ProjectRoot "frontend\assets\products"
$ManifestPath = Join-Path $ProductsDir "image-manifest.json"

if (-not (Test-Path $ManifestPath)) {
    Write-Host "[WARN] image-manifest.json not found at $ManifestPath" -ForegroundColor Yellow
    exit 0
}

$manifest = Get-Content -Path $ManifestPath -Raw -Encoding UTF8 | ConvertFrom-Json
$products = @($manifest.products)

# Candidate sibling directories on Windows workstation where local Canva images may reside
$candidateDirs = New-Object System.Collections.Generic.List[string]
foreach ($extra in $ExtraSearchDirs) {
    if (-not [string]::IsNullOrWhiteSpace($extra) -and (Test-Path $extra)) {
        $candidateDirs.Add((Resolve-Path $extra).Path)
    }
}

$parentDir = Split-Path -Parent $ProjectRoot
$rootsToScan = New-Object System.Collections.Generic.List[string]
foreach ($candidateRoot in @(
    $parentDir,
    [Environment]::GetFolderPath("Desktop"),
    (Join-Path $env:USERPROFILE "OneDrive\Desktop"),
    (Join-Path $env:USERPROFILE "Downloads"),
    [Environment]::GetFolderPath("MyDocuments")
)) {
    if (-not [string]::IsNullOrWhiteSpace($candidateRoot) -and (Test-Path $candidateRoot)) {
        $rootsToScan.Add((Resolve-Path $candidateRoot).Path)
    }
}

foreach ($scanRoot in ($rootsToScan | Select-Object -Unique)) {
    if (-not (Test-Path $scanRoot)) { continue }
    $siblings = Get-ChildItem -Path $scanRoot -Directory -Filter "*JewelWise*" -ErrorAction SilentlyContinue
    foreach ($sib in $siblings) {
        if ($sib.FullName -eq $ProjectRoot) { continue }
        foreach ($subPath in @(
            "frontend\assets\products",
            "JewelWise\frontend\assets\products",
            "JewelWise-Integrated\frontend\assets\products",
            "JewelWise\JewelWise-Integrated\frontend\assets\products"
        )) {
            $probe = Join-Path $sib.FullName $subPath
            if (Test-Path $probe) {
                $candidateDirs.Add($probe)
            }
        }
    }
}

$uniqueCandidates = @($candidateDirs | Where-Object { $_ -ne $ProductsDir } | Select-Object -Unique)

$presentCount = 0
$restoredCount = 0
$missingList = New-Object System.Collections.Generic.List[object]

foreach ($p in $products) {
    $filename = [string]$p.imageFilename
    if ([string]::IsNullOrWhiteSpace($filename)) { continue }
    $targetPath = Join-Path $ProductsDir $filename

    if ((Test-Path $targetPath) -and ((Get-Item $targetPath).Length -gt 0)) {
        $presentCount++
        continue
    }

    $copied = $false
    foreach ($srcDir in $uniqueCandidates) {
        $candidateFile = Join-Path $srcDir $filename
        if ((Test-Path $candidateFile) -and ((Get-Item $candidateFile).Length -gt 0)) {
            Copy-Item -Path $candidateFile -Destination $targetPath -Force:$false
            $restoredCount++
            $presentCount++
            $copied = $true
            break
        }
    }

    if (-not $copied) {
        $missingList.Add([PSCustomObject]@{
            ProductId = $p.productId
            Name      = $p.name
            Category  = $p.category
            Filename  = $filename
        })
    }
}

Write-Host ""
Write-Host "==> Product Image Asset Audit ($ProductsDir)" -ForegroundColor Cyan
Write-Host "    Total manifest items : $($products.Count)"
Write-Host "    Images present       : $presentCount (restored from sibling folders: $restoredCount)" -ForegroundColor Green
if ($missingList.Count -gt 0) {
    Write-Host "    Missing local images : $($missingList.Count) (UI will show clean category SVG artwork until added)" -ForegroundColor Yellow
    Write-Host "    First missing files  : $(($missingList | Select-Object -First 10 | ForEach-Object { $_.Filename }) -join ', ')" -ForegroundColor DarkGray
    Write-Host "    Note: Copy your 64 Canva JPGs into frontend\assets\products\ OR run generate-catalogue-images.mjs with GEMINI_API_KEY." -ForegroundColor DarkGray
    if ($FailOnMissing) {
        exit 1
    }
} else {
    Write-Host "    All 70/70 catalogue images verified on disk." -ForegroundColor Green
}
