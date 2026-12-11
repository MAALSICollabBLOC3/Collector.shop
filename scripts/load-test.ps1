param(
    [int]$PublicVus = 20,
    [int]$AuthVus = 5,
    [string]$Duration = "1m"
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
Set-Location (Join-Path $root "docker")

$env:K6_PUBLIC_VUS = $PublicVus
$env:K6_AUTH_VUS = $AuthVus
$env:K6_DURATION = $Duration

New-Item -ItemType Directory -Force -Path (Join-Path $root "scripts\k6\results") | Out-Null

docker compose --profile load run --rm k6
if ($LASTEXITCODE -ne 0) {
    exit $LASTEXITCODE
}

Write-Host "Rapport k6 : scripts/k6/results/summary.json"
