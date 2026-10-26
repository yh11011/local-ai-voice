# Reproducible AI model fetcher for Local AI Voice (Windows PowerShell)
# Usage:
#   .\scripts\fetch-models.ps1 -Model gemma4
#   .\scripts\fetch-models.ps1 -Model gemma4-mtp
#   $env:HF_TOKEN="hf_xxx"; .\scripts\fetch-models.ps1 -Model gemma3n
#   $env:HF_TOKEN="hf_xxx"; .\scripts\fetch-models.ps1 -Model all

param(
    [ValidateSet("gemma4", "gemma4-mtp", "gemma3n", "all")]
    [string]$Model = "gemma4",
    [string]$OutDir = (Join-Path (Get-Location) "models")
)

$ErrorActionPreference = "Stop"
if (-not (Test-Path $OutDir)) {
    New-Item -ItemType Directory -Path $OutDir | Out-Null
}

$Gemma3nUrl = "https://huggingface.co/google/gemma-3n-E2B-it-litert-lm/resolve/ba9ca88da013b537b6ed38108be609b8db1c3a16/gemma-3n-E2B-it-int4.litertlm?download=true"
$Gemma3nFile = Join-Path $OutDir "gemma-3n-E2B-it-int4.litertlm"
$Gemma3nSize = 3655827456L
$Gemma3nSha256 = "2ed7bc3a0026c93d5b8a4544b352d9d00cd66ff0bac3ef6a20ac3d2cba4010d6"

$Gemma4GalleryUrl = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/6e5c4f1e395deb959c494953478fa5cec4b8008f/gemma-4-E2B-it.litertlm?download=true"
$Gemma4GalleryFile = Join-Path $OutDir "gemma-4-E2B-it.litertlm"
$Gemma4GallerySize = 2588147712L

$Gemma4MtpUrl = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/7fa1d78473894f7e736a21d920c3aa80f950c0db/gemma-4-E2B-it.litertlm?download=true"
$Gemma4MtpFile = Join-Path $OutDir "gemma-4-E2B-it-mtp.litertlm"
$Gemma4MtpSize = 2583085056L

function Assert-FileSize([string]$Path, [long]$ExpectedSize) {
    if (-not (Test-Path $Path)) {
        throw "File not found: $Path"
    }
    $actual = (Get-Item $Path).Length
    if ($actual -ne $ExpectedSize) {
        throw "Size mismatch for ${Path}: expected $ExpectedSize bytes, got $actual bytes"
    }
    Write-Host "[OK] Verified size: $Path ($actual bytes)"
}

function Get-Gemma4Gallery {
    Write-Host "==> Downloading Gemma 4 E2B (Xiaomi 15 Gallery revision, ungated, 2.41 GiB)..."
    & curl.exe -fL --retry 3 -C - -o $Gemma4GalleryFile $Gemma4GalleryUrl
    if ($LASTEXITCODE -ne 0) { throw "curl failed with exit code $LASTEXITCODE" }
    Assert-FileSize $Gemma4GalleryFile $Gemma4GallerySize
}

function Get-Gemma4Mtp {
    Write-Host "==> Downloading Gemma 4 E2B (Latest MTP speculative-decoding revision, ungated, 2.41 GiB)..."
    & curl.exe -fL --retry 3 -C - -o $Gemma4MtpFile $Gemma4MtpUrl
    if ($LASTEXITCODE -ne 0) { throw "curl failed with exit code $LASTEXITCODE" }
    Assert-FileSize $Gemma4MtpFile $Gemma4MtpSize
}

function Get-Gemma3n {
    if ([string]::IsNullOrWhiteSpace($env:HF_TOKEN)) {
        throw "HF_TOKEN environment variable is required to download google/gemma-3n-E2B-it-litert-lm (gated repo)."
    }
    Write-Host "==> Downloading Gemma 3n E2B (M3 baseline revision, 3.40 GiB)..."
    & curl.exe -fL --retry 3 -C - -H "Authorization: Bearer $($env:HF_TOKEN)" -o $Gemma3nFile $Gemma3nUrl
    if ($LASTEXITCODE -ne 0) { throw "curl failed with exit code $LASTEXITCODE" }
    Assert-FileSize $Gemma3nFile $Gemma3nSize
    $hash = (Get-FileHash -Path $Gemma3nFile -Algorithm SHA256).Hash.ToLowerInvariant()
    if ($hash -ne $Gemma3nSha256) {
        throw "SHA-256 mismatch for ${Gemma3nFile}: expected $Gemma3nSha256, got $hash"
    }
    Write-Host "[OK] Verified SHA-256: $hash"
}

switch ($Model) {
    "gemma4"     { Get-Gemma4Gallery }
    "gemma4-mtp" { Get-Gemma4Mtp }
    "gemma3n"    { Get-Gemma3n }
    "all"        { Get-Gemma4Gallery; Get-Gemma4Mtp; Get-Gemma3n }
}
