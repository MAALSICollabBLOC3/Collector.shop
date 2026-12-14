param(
    [int]$PublicVus = 20,
    [int]$AuthVus = 5,
    [string]$Duration = "1m",
    [ValidateSet("Minikube", "DockerCompose")]
    [string]$Environnement = "Minikube"
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
Set-Location (Join-Path $root "docker")

if ($Environnement -eq "Minikube") {
    $gatewayUrl = "https://collector.localhost"
    $keycloakUrl = "https://auth.collector.localhost"
} else {
    $gatewayUrl = "http://localhost:8080"
    $keycloakUrl = "http://localhost:8180"
}

$env:K6_PUBLIC_VUS = $PublicVus
$env:K6_AUTH_VUS = $AuthVus
$env:K6_DURATION = $Duration

New-Item -ItemType Directory -Force -Path (Join-Path $root "scripts\k6\results") | Out-Null

if ($Environnement -eq "Minikube") {
    docker run --rm `
        --add-host "collector.localhost=host-gateway" `
        --add-host "auth.collector.localhost=host-gateway" `
        -e "GATEWAY_URL=$gatewayUrl" `
        -e "KEYCLOAK_URL=$keycloakUrl" `
        -e "PUBLIC_VUS=$PublicVus" `
        -e "AUTH_VUS=$AuthVus" `
        -e "LOAD_DURATION=$Duration" `
        -e "K6_INSECURE_SKIP_TLS_VERIFY=true" `
        -v "${root}\scripts\k6:/scripts:ro" `
        -v "${root}\scripts\k6\results:/tmp/results" `
        grafana/k6:1.0.0 run /scripts/load-test.js
} else {
    docker compose --profile load run --rm `
        -e "GATEWAY_URL=$gatewayUrl" `
        -e "KEYCLOAK_URL=$keycloakUrl" `
        k6
}
if ($LASTEXITCODE -ne 0) {
    exit $LASTEXITCODE
}

Write-Host "Rapport k6 : scripts/k6/results/summary.json"
