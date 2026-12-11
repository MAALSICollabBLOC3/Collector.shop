<#
.SYNOPSIS
    Lance la CI alternative Jenkins de Collector.shop en local (Docker Desktop),
    entièrement configurée, puis démarre un premier build.

.DESCRIPTION
    Étapes (le script peut être relancé sans risque) :
      1. Docker     : vérifie que Docker Desktop tourne en conteneurs Linux.
      2. Secrets    : génère jenkins/.env (compte admin, mot de passe aléatoire)
                      s'il n'existe pas ; le mot de passe est conservé ensuite.
      3. Image      : construit l'image collector-jenkins:local (jenkins/Dockerfile :
                      Jenkins + Java 25 + Node 26 + plugins).
      4. Conteneur  : (re)crée le conteneur collector-jenkins. Configuration lue dans
                      jenkins/casc.yaml ; historique gardé dans le volume
                      collector-jenkins-home.
      5. Attente    : attend que Jenkins réponde et que le job collector-shop existe.
      6. Build      : lance un premier build (ensuite, Jenkins vérifie GitHub toutes
                      les 5 minutes et relance un build à chaque nouveau commit).

    Jenkins lit le Jenkinsfile SUR GITHUB : la branche suivie doit être poussée.

.PARAMETER Branche
    Branche GitHub suivie par Jenkins (dev par défaut). Elle doit contenir le Jenkinsfile.

.PARAMETER Port
    Port de l'interface Jenkins sur le PC (8085 par défaut ; 8080 est pris par la
    gateway quand l'application tourne avec docker compose).

.PARAMETER SansBuild
    Ne lance pas de build après le démarrage.

.PARAMETER Arreter
    Arrête Jenkins. Configuration et historique sont conservés (relancer le script
    pour reprendre).

.PARAMETER Supprimer
    Supprime Jenkins : conteneur, image, volume (historique des builds) et jenkins/.env.

.EXAMPLE
    .\scripts\jenkins-up.ps1
.EXAMPLE
    .\scripts\jenkins-up.ps1 -Branche feat/jenkins
.EXAMPLE
    .\scripts\jenkins-up.ps1 -Arreter
#>
[CmdletBinding()]
param(
    [string]$Branche = 'dev',
    [int]$Port = 8085,
    [switch]$SansBuild,
    [switch]$Arreter,
    [switch]$Supprimer
)

# Comme k8s-up.ps1 : 'Continue', car avec 'Stop' Windows PowerShell 5.1 arrête le script
# dès qu'une commande native écrit sur stderr. Les codes de retour sont testés à la main.
$ErrorActionPreference = 'Continue'

$Racine = Split-Path -Parent $PSScriptRoot
$DossierJenkins = Join-Path $Racine 'jenkins'
$FichierEnv = Join-Path $DossierJenkins '.env'
$Conteneur = 'collector-jenkins'
$Image = 'collector-jenkins:local'
$Volume = 'collector-jenkins-home'

function Write-Etape([string]$Texte) { Write-Host "`n==> $Texte" -ForegroundColor Cyan }
function Write-Ok([string]$Texte) { Write-Host "  OK  $Texte" -ForegroundColor Green }
function Write-Attention([string]$Texte) { Write-Host "  !   $Texte" -ForegroundColor Yellow }
function Stop-Erreur([string]$Texte) { Write-Host "`nERREUR : $Texte" -ForegroundColor Red; exit 1 }

function Test-Conteneur {
    docker container inspect $Conteneur *> $null
    return ($LASTEXITCODE -eq 0)
}

# Lit jenkins/.env (CLE=valeur) dans une table
function Read-FichierEnv {
    $valeurs = [ordered]@{}
    if (Test-Path $FichierEnv) {
        foreach ($ligne in Get-Content $FichierEnv) {
            if ($ligne -match '^\s*([A-Z_]+)=(.*)$') { $valeurs[$Matches[1]] = $Matches[2] }
        }
    }
    return $valeurs
}

function New-MotDePasse {
    $octets = New-Object byte[] 24
    [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($octets)
    return ([Convert]::ToBase64String($octets) -replace '[+/=]', '').Substring(0, 24)
}

# ---------------------------------------------------------------------------
# 1. Docker
# ---------------------------------------------------------------------------
Write-Etape 'Docker'
if (-not (Get-Command docker -ErrorAction SilentlyContinue)) {
    Stop-Erreur 'docker introuvable : installer Docker Desktop (https://www.docker.com/products/docker-desktop/).'
}
$osDocker = docker version --format '{{.Server.Os}}' 2>$null
if ($LASTEXITCODE -ne 0) { Stop-Erreur 'Docker Desktop ne répond pas : le démarrer puis relancer le script.' }
if ($osDocker -ne 'linux') { Stop-Erreur 'Docker Desktop est en conteneurs Windows : passer en conteneurs Linux (menu Docker Desktop).' }
Write-Ok 'Docker Desktop répond (conteneurs Linux)'

# ---------------------------------------------------------------------------
# Arrêt / suppression
# ---------------------------------------------------------------------------
if ($Arreter) {
    Write-Etape 'Arrêt de Jenkins'
    if (Test-Conteneur) { docker stop $Conteneur | Out-Null; Write-Ok 'Jenkins arrêté (relancer le script pour reprendre)' }
    else { Write-Ok 'Jenkins n''est pas lancé' }
    exit 0
}

if ($Supprimer) {
    Write-Etape 'Suppression de Jenkins'
    if (Test-Conteneur) { docker rm -f $Conteneur | Out-Null }
    docker volume rm $Volume *> $null
    docker image rm $Image *> $null
    if (Test-Path $FichierEnv) { Remove-Item $FichierEnv }
    Write-Ok 'Conteneur, volume, image et jenkins/.env supprimés'
    exit 0
}

$memoire = [double](docker info --format '{{.MemTotal}}')
if ($memoire -lt 6GB) {
    Write-Attention ("Docker Desktop n'a que {0:N1} Go de mémoire : 8 Go ou plus conseillés pour les builds." -f ($memoire / 1GB))
}

# La branche doit exister sur GitHub : Jenkins y lit le Jenkinsfile
git -C $Racine ls-remote --exit-code --heads origin $Branche *> $null
if ($LASTEXITCODE -ne 0) {
    Write-Attention "La branche '$Branche' n'existe pas sur GitHub : le build échouera tant qu'elle n'est pas poussée."
}

# ---------------------------------------------------------------------------
# 2. Secrets (jenkins/.env, ignoré par git)
# ---------------------------------------------------------------------------
Write-Etape 'Secrets'
$envJenkins = Read-FichierEnv
if (-not $envJenkins['JENKINS_ADMIN_ID']) { $envJenkins['JENKINS_ADMIN_ID'] = 'admin' }
if (-not $envJenkins['JENKINS_ADMIN_PASSWORD']) {
    $envJenkins['JENKINS_ADMIN_PASSWORD'] = New-MotDePasse
    Write-Ok 'Mot de passe admin généré dans jenkins/.env'
} else {
    Write-Ok 'Mot de passe admin conservé (jenkins/.env)'
}
$envJenkins['JENKINS_BRANCHE'] = $Branche
$envJenkins['JENKINS_PORT'] = "$Port"
$envJenkins.GetEnumerator() | ForEach-Object { "$($_.Key)=$($_.Value)" } | Set-Content -Path $FichierEnv -Encoding ascii

# ---------------------------------------------------------------------------
# 3. Image
# ---------------------------------------------------------------------------
Write-Etape 'Image Jenkins (quelques minutes la première fois)'
docker build --pull -t $Image $DossierJenkins
if ($LASTEXITCODE -ne 0) { Stop-Erreur 'La construction de l''image Jenkins a échoué (voir ci-dessus).' }
Write-Ok "Image $Image construite"

# ---------------------------------------------------------------------------
# 4. Conteneur (recréé à chaque lancement : la configuration vient de l'image)
# ---------------------------------------------------------------------------
Write-Etape 'Conteneur Jenkins'
if (Test-Conteneur) { docker rm -f $Conteneur | Out-Null }

$occupe = Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue
if ($occupe) { Stop-Erreur "Le port $Port est déjà utilisé : relancer avec -Port <autre port>." }

# -u root et socket Docker : les tests Testcontainers (PostgreSQL, Kafka) lancent leurs
# conteneurs sur le Docker de Docker Desktop, joignables par host.docker.internal.
docker run -d --name $Conteneur -u root `
    -p "${Port}:8080" `
    -v "${Volume}:/var/jenkins_home" `
    -v /var/run/docker.sock:/var/run/docker.sock `
    -e TESTCONTAINERS_HOST_OVERRIDE=host.docker.internal `
    --env-file $FichierEnv `
    $Image | Out-Null
if ($LASTEXITCODE -ne 0) { Stop-Erreur 'Le conteneur Jenkins n''a pas démarré.' }
Write-Ok "Conteneur $Conteneur démarré"

# ---------------------------------------------------------------------------
# 5. Attente de Jenkins et du job
# ---------------------------------------------------------------------------
Write-Etape 'Démarrage de Jenkins'
$url = "http://localhost:$Port"
$jeton = [Convert]::ToBase64String([Text.Encoding]::ASCII.GetBytes(
        "$($envJenkins['JENKINS_ADMIN_ID']):$($envJenkins['JENKINS_ADMIN_PASSWORD'])"))
$entetes = @{ Authorization = "Basic $jeton" }

$pret = $false
for ($i = 0; $i -lt 90; $i++) {
    if ((docker container inspect -f '{{.State.Running}}' $Conteneur 2>$null) -ne 'true') { break }
    try {
        Invoke-WebRequest "$url/job/collector-shop/api/json" -Headers $entetes -UseBasicParsing -TimeoutSec 5 -ErrorAction Stop | Out-Null
        $pret = $true
        break
    } catch { Start-Sleep -Seconds 2 }
}
if (-not $pret) {
    docker logs --tail 40 $Conteneur
    Stop-Erreur 'Jenkins ou le job collector-shop n''est pas prêt après 3 minutes (journaux ci-dessus).'
}
Write-Ok 'Jenkins prêt, job collector-shop créé'

# ---------------------------------------------------------------------------
# 6. Premier build
# ---------------------------------------------------------------------------
if (-not $SansBuild) {
    Write-Etape 'Premier build'
    try {
        $crumb = Invoke-RestMethod "$url/crumbIssuer/api/json" -Headers $entetes -SessionVariable session -ErrorAction Stop
        $entetesBuild = @{ Authorization = "Basic $jeton"; $crumb.crumbRequestField = $crumb.crumb }
        Invoke-WebRequest "$url/job/collector-shop/build" -Method Post -Headers $entetesBuild `
            -WebSession $session -UseBasicParsing -ErrorAction Stop | Out-Null
        Write-Ok 'Build lancé (le premier est long : téléchargement des dépendances Maven et npm)'
    } catch {
        Write-Attention "Build non lancé : cliquer sur « Build Now » dans Jenkins ($($_.Exception.Message))"
    }
}

# ---------------------------------------------------------------------------
# Résumé
# ---------------------------------------------------------------------------
Write-Host ''
Write-Host 'Jenkins Collector.shop est prêt' -ForegroundColor Green
Write-Host "  Interface     : $url/job/collector-shop/"
Write-Host "  Identifiant   : $($envJenkins['JENKINS_ADMIN_ID'])"
Write-Host "  Mot de passe  : $($envJenkins['JENKINS_ADMIN_PASSWORD'])   (dans jenkins/.env)"
Write-Host "  Branche suivie: $Branche (nouveau build à chaque commit, vérifié toutes les 5 min)"
Write-Host ''
Write-Host '  Arrêter   : .\scripts\jenkins-up.ps1 -Arreter'
Write-Host '  Supprimer : .\scripts\jenkins-up.ps1 -Supprimer'
