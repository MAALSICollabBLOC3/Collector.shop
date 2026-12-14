<#
.SYNOPSIS
    Démarre tout Collector.shop sur minikube (Windows) : prérequis, application,
    monitoring, accès aux interfaces.

.DESCRIPTION
    Étapes (chacune peut être relancée sans risque) :
      1. Outils     : git, docker, kubectl, minikube, helm, make (installés avec
                      winget s'ils manquent).
      2. Docker     : démarre Docker Desktop, vérifie la mémoire allouée à WSL2
                      (crée %USERPROFILE%\.wslconfig si besoin).
      3. minikube   : démarre le cluster avec Calico (NetworkPolicy), puis
                      active metrics-server et dashboard (sans addon ingress NGINX).
      4. Secrets    : génère docker/.env (secrets aléatoires) s'il n'existe pas ;
                      sinon y ajoute les clés de docker/.env.example qui manquent.
      5. Images     : vérifie que les images de k8s/app/kustomization.yaml sont
                      publiées sur ghcr.io ; sinon s'arrête et les liste. Le script
                      ne construit ni ne publie aucune image (rôle de images.yml).
      6. Sécurité   : make -C k8s/securite deploy (cert-manager, Traefik, TLS,
                      middlewares, NetworkPolicies et retrait d'une ancienne release Gateway),
                      puis ajout de la CA locale au magasin de confiance Windows.
      7. Application: make -C k8s/app apply wait keycloak-admin (console admin
                      Keycloak sur http://localhost:8180). Avec -AvecArgoCD :
                      Secret seulement, puis Argo CD déploie depuis GitHub.
      8. Monitoring : make -C k8s/monitoring install (sauf -SansMonitoring),
                      puis install-headlamp si -AvecHeadlamp.
      9. k6         : installe k6 Operator et lance le TestRun si -AvecK6.
      10. Accès     : minikube tunnel + port-forwards en arrière-plan (dont
                      Keycloak admin sur 8180), puis
                      affichage des URLs et des identifiants.

.PARAMETER SansMonitoring
    Ne déploie pas la stack de monitoring (Prometheus, Grafana, Loki...).

.PARAMETER AvecHeadlamp
    Installe aussi Headlamp (interface web Kubernetes, vue Map = cartographie
    du cluster) dans kube-system, accessible sur http://localhost:4466.
    Le jeton de connexion affiché donne les droits cluster-admin : réservé au
    minikube local. Compatible avec -SansMonitoring.

.PARAMETER AvecK6
    Installe k6 Operator dans le namespace k6-operator, puis déploie le
    ConfigMap et le TestRun de charge depuis k8s/app/k6-test-run.yaml.

.PARAMETER AvecArgoCD
    Déploie l'application en GitOps : installe Argo CD (namespace argocd), qui
    déploie k8s/app depuis GitHub et le maintient conforme (synchronisation
    automatique ; toute modification faite à la main avec kubectl est annulée).
    Le script crée seulement le Secret collector-secrets. Interface sur
    https://localhost:8443 (port-forward). Voir k8s/README.md.

.PARAMETER ArgoCDBranche
    Branche GitHub suivie par Argo CD avec -AvecArgoCD (main par défaut). Pour
    tester une branche, elle doit d'abord être poussée sur GitHub.

.PARAMETER Arreter
    Arrête le tunnel et les port-forwards lancés par ce script, puis minikube.
    Le cluster et ses données sont conservés (minikube start pour reprendre).

.PARAMETER Reinitialiser
    Supprime le cluster minikube et en recrée un neuf (données perdues), puis
    redéploie tout. À utiliser si minikube est dans un état incohérent.

.PARAMETER Oui
    Répond oui aux confirmations (redémarrage de WSL / Docker Desktop).

.EXAMPLE
    powershell -ExecutionPolicy Bypass -File scripts\k8s-up.ps1
.EXAMPLE
    powershell -ExecutionPolicy Bypass -File scripts\k8s-up.ps1 -SansMonitoring
.EXAMPLE
    powershell -ExecutionPolicy Bypass -File scripts\k8s-up.ps1 -AvecHeadlamp
.EXAMPLE
    powershell -ExecutionPolicy Bypass -File scripts\k8s-up.ps1 -AvecK6
.EXAMPLE
    powershell -ExecutionPolicy Bypass -File scripts\k8s-up.ps1 -AvecArgoCD -ArgoCDBranche feat/argocd-gitops
.EXAMPLE
    powershell -ExecutionPolicy Bypass -File scripts\k8s-up.ps1 -Arreter
.EXAMPLE
    powershell -ExecutionPolicy Bypass -File scripts\k8s-up.ps1 -Reinitialiser
#>
[CmdletBinding()]
param(
    [switch]$SansMonitoring,
    [switch]$AvecHeadlamp,
    [switch]$AvecArgoCD,
    [switch]$AvecK6,
    [ValidatePattern('^[A-Za-z0-9._/-]+$')]
    [string]$ArgoCDBranche = 'main',
    [switch]$Arreter,
    [switch]$Oui,
    [switch]$Reinitialiser,
    [string]$MinikubeMemoire = '8g',
    [int]$MinikubeCpus = 4
)

# 'Continue' : sous Windows PowerShell 5.1, 'Stop' transformerait en erreur
# fatale le moindre message d'une commande externe redirigé (2>, *>). Les
# échecs sont détectés explicitement via $LASTEXITCODE.
$ErrorActionPreference = 'Continue'
$RepoRoot = (Resolve-Path (Join-Path $PSScriptRoot '..') -ErrorAction Stop).Path
# Processus lancés en arrière-plan (tunnel, port-forwards) : pour les arrêter ensuite
$FichierPids = Join-Path $env:TEMP 'collector-k8s-processus.txt'

# Ports locaux des interfaces (port local -> service Kubernetes), mêmes ports
# que les cibles du Makefile de k8s/monitoring. Groupe : option qui les active.
$PortForwards = @(
    @{ Nom = 'Grafana';      Port = 3000; Ns = 'monitoring';  Svc = 'monitoring-grafana';                      Cible = 80;   Groupe = 'Monitoring' },
    @{ Nom = 'Prometheus';   Port = 9090; Ns = 'monitoring';  Svc = 'monitoring-kube-prometheus-prometheus';   Cible = 9090; Groupe = 'Monitoring' },
    @{ Nom = 'Alertmanager'; Port = 9093; Ns = 'monitoring';  Svc = 'monitoring-kube-prometheus-alertmanager'; Cible = 9093; Groupe = 'Monitoring' },
    @{ Nom = 'Headlamp';     Port = 4466; Ns = 'kube-system'; Svc = 'headlamp';                                Cible = 80;   Groupe = 'Headlamp' },
    # Console d'administration Keycloak : jamais routée par Traefik, seulement
    # par ce port-forward (port fixé par KC_HOSTNAME_ADMIN dans keycloak.yaml)
    @{ Nom = 'Keycloak admin'; Port = 8180; Ns = 'collector'; Svc = 'keycloak';                                Cible = 8080; Groupe = 'Keycloak' },
    # Interface Argo CD : jamais publiée par Traefik (HTTPS, certificat émis par la CA locale)
    @{ Nom = 'Argo CD';      Port = 8443; Ns = 'argocd';      Svc = 'argocd-server';                           Cible = 443;  Groupe = 'ArgoCD' }
)
$GroupesActifs = @('Keycloak')
if (-not $SansMonitoring) { $GroupesActifs += 'Monitoring' }
if ($AvecHeadlamp)        { $GroupesActifs += 'Headlamp' }
if ($AvecArgoCD)          { $GroupesActifs += 'ArgoCD' }
$PortDashboard = 8001

# -----------------------------------------------------------------------------
#  Affichage
# -----------------------------------------------------------------------------
function Write-Etape([string]$Texte) { Write-Host "`n==> $Texte" -ForegroundColor Cyan }
function Write-Ok([string]$Texte)    { Write-Host "    [OK] $Texte" -ForegroundColor Green }
function Write-Info([string]$Texte)  { Write-Host "    $Texte" }
function Write-Alerte([string]$Texte){ Write-Host "    [!] $Texte" -ForegroundColor Yellow }
function Stop-Script([string]$Texte) { Write-Host "`n[ERREUR] $Texte" -ForegroundColor Red; exit 1 }

function Confirm-Action([string]$Question) {
    if ($Oui) { return $true }
    $r = Read-Host "    $Question (o/N)"
    return ($r -match '^(o|oui|y|yes)$')
}

# -----------------------------------------------------------------------------
#  Outils
# -----------------------------------------------------------------------------

# Recharge le PATH depuis le registre : un outil installé par winget pendant
# l'exécution devient utilisable sans relancer le terminal ni VS Code.
function Update-SessionPath {
    $env:Path = [Environment]::GetEnvironmentVariable('Path', 'Machine') + ';' +
                [Environment]::GetEnvironmentVariable('Path', 'User')
}

function Test-Commande([string]$Nom) {
    return [bool](Get-Command $Nom -ErrorAction SilentlyContinue)
}

function Install-Outil([string]$Commande, [string]$WingetId) {
    if (Test-Commande $Commande) { Write-Ok "$Commande présent"; return }
    if (-not (Test-Commande 'winget')) {
        Stop-Script "'$Commande' est absent et winget n'est pas disponible pour l'installer (paquet winget : $WingetId)."
    }
    Write-Info "Installation de $Commande ($WingetId)..."
    # --source winget : évite la source msstore (erreurs de certificat sur certains réseaux)
    winget install --id $WingetId -e --source winget --accept-source-agreements `
        --accept-package-agreements --disable-interactivity | Out-Null
    Update-SessionPath
    if (-not (Test-Commande $Commande)) {
        Stop-Script "Installation de '$Commande' échouée. Installez-le à la main (winget install --id $WingetId), puis relancez."
    }
    Write-Ok "$Commande installé"
}

# Bash de Git for Windows : les Makefiles du dépôt sont écrits pour bash
function Get-Bash {
    $git = (Get-Command git).Source                     # ...\Git\cmd\git.exe
    $bash = Join-Path (Split-Path (Split-Path $git)) 'bin\bash.exe'
    if (-not (Test-Path $bash)) { Stop-Script "bash de Git introuvable ($bash)." }
    return $bash
}

function Invoke-Make([string]$Dossier, [string]$Cible) {
    Push-Location $RepoRoot
    try {
        & $script:Bash -c "make -C $Dossier $Cible"
        if ($LASTEXITCODE -ne 0) { Stop-Script "'make -C $Dossier $Cible' a échoué (code $LASTEXITCODE). Voir les messages ci-dessus." }
    } finally { Pop-Location }
}

# -----------------------------------------------------------------------------
#  Docker Desktop
# -----------------------------------------------------------------------------
function Test-Docker {
    docker info *> $null
    return ($LASTEXITCODE -eq 0)
}

function Start-DockerDesktop {
    $candidats = @(
        "$env:ProgramFiles\Docker\Docker\Docker Desktop.exe",
        "$env:LOCALAPPDATA\Programs\DockerDesktop\Docker Desktop.exe",
        "$env:LOCALAPPDATA\Programs\Docker\Docker\Docker Desktop.exe"
    )
    $exe = $candidats | Where-Object { Test-Path $_ } | Select-Object -First 1
    if (-not $exe) { Stop-Script "Docker Desktop.exe introuvable. Démarrez Docker Desktop à la main, puis relancez." }
    Write-Info "Démarrage de Docker Desktop..."
    Start-Process $exe
    for ($i = 0; $i -lt 60; $i++) {
        Start-Sleep -Seconds 5
        if (Test-Docker) { Write-Ok 'Docker Desktop démarré'; return }
    }
    Stop-Script "Docker Desktop ne répond pas après 5 minutes."
}

function Restart-DockerDesktop {
    Get-Process 'Docker Desktop' -ErrorAction SilentlyContinue | Stop-Process -Force
    wsl --shutdown
    Start-Sleep -Seconds 5
    Start-DockerDesktop
}

# minikube (8 Go) tourne DANS la VM WSL2 de Docker Desktop, qui n'a par défaut
# que la moitié de la RAM du PC.
function Confirm-MemoireDocker {
    $memMinikubeGo = [double]($MinikubeMemoire -replace '[^0-9.]', '')
    $requisGo = $memMinikubeGo + 1
    $dockerGo = [math]::Round([double](docker info --format '{{.MemTotal}}') / 1GB, 1)
    if ($dockerGo -ge $requisGo) { Write-Ok "Mémoire Docker : $dockerGo Go"; return }

    $pcGo = [math]::Round((Get-CimInstance Win32_ComputerSystem).TotalPhysicalMemory / 1GB)
    Write-Alerte "Docker n'a que $dockerGo Go, il en faut au moins $requisGo pour minikube ($MinikubeMemoire)."
    $wslconfig = Join-Path $env:USERPROFILE '.wslconfig'
    if (Test-Path $wslconfig) {
        Stop-Script "Augmentez 'memory=' dans $wslconfig (au moins $([math]::Ceiling($requisGo + 1))GB), puis lancez 'wsl --shutdown' et redémarrez Docker Desktop."
    }
    $memWsl = [math]::Min($pcGo - 4, [math]::Ceiling($requisGo + 2))
    if ($memWsl -lt $requisGo) {
        Stop-Script "Le PC n'a que $pcGo Go de RAM. Relancez avec moins de mémoire, par ex. -MinikubeMemoire 6g -SansMonitoring."
    }
    $cpus = [math]::Min(8, [Environment]::ProcessorCount)
    Write-Info "Création de $wslconfig (memory=${memWsl}GB, processors=$cpus)."
    if (-not (Confirm-Action "Cela redémarre WSL et Docker Desktop (conteneurs en cours arrêtés). Continuer ?")) {
        Stop-Script 'Annulé.'
    }
    $contenu = "[wsl2]`r`n# Mémoire et CPU alloués à WSL2 (Docker Desktop + minikube)`r`nmemory=${memWsl}GB`r`nprocessors=$cpus`r`n"
    [IO.File]::WriteAllText($wslconfig, $contenu, (New-Object Text.UTF8Encoding($false)))
    Restart-DockerDesktop
}

# -----------------------------------------------------------------------------
#  Processus en arrière-plan (tunnel, port-forwards)
# -----------------------------------------------------------------------------

# Arrête le tunnel et les redirections d'un lancement précédent.
# On cible les processus par leur ligne de commande, pas seulement par le PID
# enregistré : installés par Chocolatey, kubectl et minikube passent par un
# « shim » qui lance le vrai programme ; arrêter le shim laissait l'enfant
# tourner, orphelin et branché sur un cluster qui n'existe parfois plus.
# Deux tunnels se disputeraient aussi le port 80.
function Stop-ProcessusArrierePlan {
    if (Test-Path $FichierPids) {
        Get-Content $FichierPids | ForEach-Object {
            Stop-Process -Id ([int]$_) -Force -ErrorAction SilentlyContinue
        }
        Remove-Item $FichierPids -Force
    }
    $services = ($PortForwards | ForEach-Object { [regex]::Escape($_.Svc) }) -join '|'
    $signature = "\stunnel\b|\sproxy\s+--port=$PortDashboard\b|port-forward\s+svc/($services)\s"
    Get-CimInstance Win32_Process -Filter "Name='kubectl.exe' OR Name='minikube.exe'" |
        Where-Object { $_.CommandLine -match $signature } |
        ForEach-Object { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }
    Start-Sleep -Seconds 1   # laisse Windows libérer les ports
}

function Start-ArrierePlan([string]$Exe, [string[]]$Arguments) {
    $p = Start-Process -FilePath $Exe -ArgumentList $Arguments -WindowStyle Hidden -PassThru
    Add-Content -Path $FichierPids -Value $p.Id
    return $p
}

# Ligne de commande du processus qui écoute sur ce port ($null si le port est libre)
function Get-ProcessusSurPort([int]$Port) {
    $c = Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue | Select-Object -First 1
    if (-not $c) { return $null }
    $p = Get-CimInstance Win32_Process -Filter "ProcessId=$($c.OwningProcess)"
    if ($p) { return [string]$p.CommandLine } else { return '?' }
}

# Attend qu'une URL réponde (n'importe quel code HTTP). curl.exe (livré avec
# Windows) plutôt qu'Invoke-WebRequest : Windows ne résout pas les noms
# *.localhost (seuls les navigateurs le font), on force donc 127.0.0.1.
function Wait-Url([string]$Url, [int]$Secondes = 60) {
    $hote = ([Uri]$Url).Host
    $port = ([Uri]$Url).Port
    $resolve = @()
    if ($hote -like '*.localhost') { $resolve = @('--resolve', "${hote}:${port}:127.0.0.1") }
    for ($i = 0; $i -lt $Secondes; $i += 2) {
        $code = & curl.exe -k -s -o NUL -w '%{http_code}' --max-time 3 @resolve $Url
        if ($code -and $code -ne '000' -and [int]$code -lt 500) { return $true }
        Start-Sleep -Seconds 2
    }
    return $false
}

# =============================================================================
#  -Arreter
# =============================================================================
if ($Arreter) {
    Write-Etape 'Arrêt du tunnel et des port-forwards'
    Stop-ProcessusArrierePlan
    Write-Ok 'Processus arrêtés'
    if (Test-Commande 'minikube') {
        Write-Etape 'Arrêt de minikube (données conservées)'
        minikube stop
    }
    exit 0
}

# =============================================================================
#  1. Outils
# =============================================================================
Write-Etape '1/10 Outils'
Update-SessionPath
Install-Outil 'git' 'Git.Git'
if (-not (Test-Commande 'docker')) {
    Write-Alerte "Docker Desktop n'est pas installé."
    if (Confirm-Action 'Installer Docker Desktop avec winget (droits administrateur et redémarrage du PC probablement nécessaires) ?') {
        winget install --id Docker.DockerDesktop -e --source winget --accept-source-agreements --accept-package-agreements
    }
    Stop-Script 'Après installation de Docker Desktop (et redémarrage si demandé), relancez ce script.'
}
Write-Ok 'docker présent'
Install-Outil 'kubectl'  'Kubernetes.kubectl'
Install-Outil 'minikube' 'Kubernetes.minikube'
Install-Outil 'helm'     'Helm.Helm'
Install-Outil 'make'     'ezwinports.make'
$script:Bash = Get-Bash

# =============================================================================
#  2. Docker Desktop
# =============================================================================
Write-Etape '2/10 Docker Desktop'
if (Test-Docker) { Write-Ok 'Docker Desktop démarré' } else { Start-DockerDesktop }
Confirm-MemoireDocker

# =============================================================================
#  3. minikube
# =============================================================================
Write-Etape '3/10 minikube'
if ($Reinitialiser) {
    Write-Alerte 'Réinitialisation demandée : suppression du cluster minikube (données comprises).'
    if (-not (Confirm-Action 'Supprimer le cluster et en recréer un neuf ?')) { Stop-Script 'Annulé.' }
    minikube delete
}
# Profil minikube présent mais conteneur Docker supprimé (ex. à la main dans
# Docker Desktop) : minikube recréerait un nœud qui ne démarre jamais
# (kubelet sans configuration). Le cluster est de toute façon perdu : on
# supprime le profil pour repartir proprement.
docker container inspect minikube *> $null
$conteneurPresent = ($LASTEXITCODE -eq 0)
$profilPresent = Test-Path (Join-Path $env:USERPROFILE '.minikube\profiles\minikube\config.json')
if ($profilPresent -and -not $conteneurPresent -and -not $Reinitialiser) {
    Write-Alerte "Le conteneur Docker de minikube a disparu : le cluster est perdu, il va être recréé."
    minikube delete
}
minikube status *> $null
if ($LASTEXITCODE -eq 0) {
    Write-Ok 'minikube tourne déjà'
} else {
    # Sur un cluster existant, minikube garde la mémoire/CPU choisies à sa création
    minikube start --driver=docker --memory $MinikubeMemoire --cpus $MinikubeCpus --cni=calico
    if ($LASTEXITCODE -ne 0) {
        Stop-Script "minikube start a échoué. Relancez avec -Reinitialiser pour recréer un cluster neuf (diagnostic : minikube logs)."
    }
}
# L'API Kubernetes doit répondre avant d'aller plus loin. Cas rencontré : le
# conteneur minikube a disparu de Docker, minikube le recrée mais croit le
# cluster déjà initialisé, et le kubelet ne démarre jamais.
$apiPrete = $false
for ($i = 0; $i -lt 36; $i++) {
    kubectl get --raw /readyz --request-timeout=5s *> $null
    if ($LASTEXITCODE -eq 0) { $apiPrete = $true; break }
    Start-Sleep -Seconds 5
}
if (-not $apiPrete) {
    Stop-Script ("L'API Kubernetes ne répond pas après 3 minutes : le cluster minikube est dans un état incohérent.`n" +
                 "        Relancez avec -Reinitialiser pour le recréer (toutes les données du cluster sont perdues,`n" +
                 "        l'application et le monitoring sont redéployés automatiquement).")
}
Write-Ok 'API Kubernetes prête'
# Les NetworkPolicies ne sont appliquées que si le CNI supporte ces règles.
kubectl -n kube-system get daemonset calico-node *> $null
if ($LASTEXITCODE -ne 0) {
    Stop-Script "Le cluster existant n'utilise pas Calico. Sauvegardez vos données puis relancez avec -Reinitialiser (cela supprime le cluster et ses volumes)."
}
kubectl -n kube-system wait --for=condition=ready pod -l k8s-app=calico-node --timeout=300s *> $null
if ($LASTEXITCODE -ne 0) { Stop-Script 'Calico ne devient pas prêt après 5 minutes.' }
# Traefik remplace l'addon ingress NGINX de Minikube.
minikube addons disable ingress *> $null
foreach ($addon in 'metrics-server', 'dashboard') {
    minikube addons enable $addon *> $null
    if ($LASTEXITCODE -ne 0) { Stop-Script "Activation de l'addon $addon échouée." }
}
Write-Ok 'Calico et addons metrics-server/dashboard prêts'

# =============================================================================
#  4. Secrets (docker/.env)
# =============================================================================
function New-StrongSecret {
    $octets = New-Object byte[] 32
    $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($octets) } finally { $rng.Dispose() }
    -join ($octets | ForEach-Object { $_.ToString('x2') })
}

Write-Etape '4/10 Secrets'
$envFile = Join-Path $RepoRoot 'docker/.env'
if (Test-Path $envFile) {
    $contenu = Get-Content $envFile -Raw
    # Mise à niveau sans écraser les secrets déjà valides. Les nouvelles clés
    # Chat sont aussi ajoutées pour les .env créés avant l'intégration du service.
    foreach ($nom in @(
        'PUBLICITE_TOKEN_SECRET',
        'PUBLICITE_PARTNER_API_KEY',
        'CHAT_DB_PASSWORD',
        'CHAT_CATALOGUE_INTERNAL_TOKEN'
    )) {
        $match = [regex]::Match($contenu, "(?m)^$nom=(.*)$")
        if (-not $match.Success -or $match.Groups[1].Value.Trim().Length -lt 32 -or $match.Groups[1].Value.Trim().StartsWith('change-me')) {
            $secret = New-StrongSecret
            if ($match.Success) {
                $contenu = [regex]::Replace($contenu, "(?m)^$nom=.*$", "$nom=$secret")
            } else {
                $contenu = $contenu.TrimEnd() + [Environment]::NewLine + "$nom=$secret" + [Environment]::NewLine
            }
        }
    }
    # Toute autre clé de .env.example absente du .env (nouveau service, nouvelle
    # variable) est ajoutée : secret aléatoire si l'exemple contient un
    # "change-me", sinon la valeur de l'exemple. Sans cela, un pod qui lit une
    # clé absente du Secret reste en CreateContainerConfigError.
    $ajoutees = @()
    foreach ($ligne in Get-Content (Join-Path $RepoRoot 'docker/.env.example')) {
        if ($ligne -notmatch '^([A-Z_][A-Z0-9_]*)=(.*)$') { continue }
        $nom = $Matches[1]; $valeur = $Matches[2]
        if ($contenu -match "(?m)^$nom=") { continue }
        if ($valeur -match 'change-me') { $valeur = New-StrongSecret }
        $contenu = $contenu.TrimEnd() + [Environment]::NewLine + "$nom=$valeur" + [Environment]::NewLine
        $ajoutees += $nom
    }
    # UTF-8 SANS BOM : kubectl lit correctement la première clé
    [IO.File]::WriteAllText($envFile, $contenu, (New-Object Text.UTF8Encoding($false)))
    Write-Ok 'docker/.env conservé ; secrets publicité et Chat absents ou trop courts complétés'
    if ($ajoutees.Count -gt 0) { Write-Ok "Clés ajoutées depuis docker/.env.example : $($ajoutees -join ', ')" }
} else {
    # Même principe que la CI : chaque placeholder reçoit un secret aléatoire.
    $exemple = Get-Content (Join-Path $RepoRoot 'docker/.env.example') -Raw
    $contenu = [regex]::Replace($exemple, 'change-me[A-Za-z0-9-]*', {
        param($m)
        New-StrongSecret
    })
    [IO.File]::WriteAllText($envFile, $contenu, (New-Object Text.UTF8Encoding($false)))
    Write-Ok 'docker/.env créé avec des secrets cryptographiquement aléatoires (64 caractères, jamais commité)'
}

# =============================================================================
#  5. Images
# =============================================================================
# L'application est déployée avec les images publiées sur ghcr.io
# par la pipeline images.yml (pull request vers main), aux tags fixés dans
# k8s/app/kustomization.yaml. Ce script ne publie jamais d'image.
Write-Etape '5/10 Images : vérification de leur publication sur ghcr.io'
# Paires "- name: <image>" / "newTag: <tag>" de la section images:
$kustomization = Get-Content (Join-Path $RepoRoot 'k8s/app/kustomization.yaml') -Raw
$paires = [regex]::Matches($kustomization, '(?m)^\s*-\s*name:\s*(\S+)\s*\r?\n\s*newTag:\s*(\S+)')
if ($paires.Count -eq 0) { Stop-Script "Aucune image trouvée dans k8s/app/kustomization.yaml (section images:)." }
$absentes = @()
foreach ($p in $paires) {
    $ref = "$($p.Groups[1].Value):$($p.Groups[2].Value)"
    # Lecture du manifeste sur le registre, sans rien télécharger ni publier
    docker manifest inspect $ref *> $null
    if ($LASTEXITCODE -eq 0) { Write-Ok "$ref publiée" } else { Write-Alerte "$ref introuvable sur ghcr.io"; $absentes += $ref }
}
if ($absentes.Count -gt 0) {
    Stop-Script ("Image(s) non publiée(s) sur ghcr.io (ou paquet privé) :`n" +
        (($absentes | ForEach-Object { "          - $_" }) -join "`n") + "`n" +
        "        Kubernetes ne pourrait pas les télécharger (ImagePullBackOff). Pour corriger :`n" +
        "          1. ouvrir une pull request vers main : la pipeline images.yml construit et publie les images ;`n" +
        "          2. après son merge, ouvrir la PR de bump avec le lien du workflow « Bump images » (onglet Actions),`n" +
        "             la merger quand sa CI passe, puis git pull (newTag de k8s/app/kustomization.yaml est alors à jour).")
}

# =============================================================================
#  6. Sécurité et application
# =============================================================================
Write-Etape "6/10 Sécurité Kubernetes (cert-manager, Traefik, TLS et nettoyage de l’ancienne Gateway)"
Invoke-Make 'k8s/securite' 'deploy'
Write-Ok 'Socle de sécurité déployé'

# CA locale : export du certificat PUBLIC uniquement (la clé privée reste dans
# le Secret cert-manager/collector-local-ca), puis ajout au magasin « Autorités
# racines de confiance » de l'utilisateur Windows, utilisé par Chrome et Edge.
# Rien n'est fait si cette CA y est déjà ; les anciennes CA du même nom (cluster
# recréé avec -Reinitialiser) sont retirées. Windows demande une confirmation
# pour chaque ajout ou retrait.
$caFichier = Join-Path $RepoRoot 'k8s/securite/collector-local-ca.crt'
$caB64 = kubectl -n cert-manager get secret collector-local-ca -o 'jsonpath={.data.tls\.crt}'
if ($LASTEXITCODE -ne 0 -or -not $caB64) {
    Write-Alerte 'CA locale introuvable (secret cert-manager/collector-local-ca) : le navigateur signalera le site comme non sécurisé.'
} else {
    [IO.File]::WriteAllBytes($caFichier, [Convert]::FromBase64String($caB64))
    $ca = New-Object System.Security.Cryptography.X509Certificates.X509Certificate2 -ArgumentList $caFichier
    $magasin = Get-ChildItem Cert:\CurrentUser\Root
    if ($magasin | Where-Object { $_.Thumbprint -eq $ca.Thumbprint }) {
        Write-Ok 'CA locale déjà approuvée par Windows'
    } else {
        foreach ($ancienne in $magasin | Where-Object { $_.Subject -eq $ca.Subject }) {
            certutil -user -delstore Root $ancienne.Thumbprint *> $null
            if ($LASTEXITCODE -eq 0) { Write-Ok "Ancienne CA locale retirée ($($ancienne.Thumbprint))" }
        }
        Write-Info 'Ajout de la CA locale au magasin de confiance : acceptez la fenêtre de confirmation Windows.'
        certutil -user -addstore -f Root $caFichier *> $null
        if ($LASTEXITCODE -eq 0) {
            Write-Ok 'CA locale approuvée (fermer puis rouvrir le navigateur ; Firefox : security.enterprise_roots.enabled)'
        } else {
            Write-Alerte "CA locale non approuvée (confirmation refusée ?). Manuellement : certutil -user -addstore -f Root $caFichier"
        }
    }
}

if ($AvecArgoCD) {
    # GitOps : Argo CD déploie k8s/app depuis GitHub et le maintient conforme
    # (synchronisation automatique, prune, selfHeal). Le script ne fait que créer
    # le Secret collector-secrets depuis docker/.env, qu'Argo CD ne gère pas.
    Write-Etape "7/10 Application par Argo CD (namespace argocd) - branche suivie : $ArgoCDBranche"
    Invoke-Make 'k8s/app' 'secrets'
    Invoke-Make 'k8s/argocd' "install apps wait ARGOCD_REVISION=$ArgoCDBranche"
    Write-Ok "Application déployée par Argo CD depuis la branche $ArgoCDBranche"
} else {
    Write-Etape '7/10 Application (namespace collector)'
    Invoke-Make 'k8s/app' 'apply wait'
    Write-Ok 'Application déployée'
}

# Console d'administration Keycloak (port-forward localhost:8180) : cible
# keycloak-admin de k8s/app/Makefile, partagée avec Linux et macOS. Appel
# direct et non Invoke-Make : un échec ne doit pas arrêter le lancement.
Push-Location $RepoRoot
& $script:Bash -c 'make -s -C k8s/app keycloak-admin' *> $null
$kcadmCode = $LASTEXITCODE
Pop-Location
if ($kcadmCode -eq 0) {
    Write-Ok 'Console admin Keycloak configurée (realm master sur http://localhost:8180)'
} else {
    Write-Alerte ("Console admin Keycloak non configurée : identifiants KEYCLOAK_ADMIN de docker/.env refusés.`n" +
                  "        Le compte admin a été créé avec un ancien mot de passe (il n'est défini qu'au premier`n" +
                  "        démarrage). Relancez avec -Reinitialiser pour repartir d'un cluster neuf (données perdues).")
}

# =============================================================================
#  8. k6 Operator
# =============================================================================
if ($AvecK6) {
    Write-Etape '8/10 k6 Operator (namespace k6-operator)'
    helm repo add grafana https://grafana.github.io/helm-charts *> $null
    if ($LASTEXITCODE -ne 0) { Stop-Script 'Ajout du dépôt Helm Grafana échoué.' }
    helm repo update grafana *> $null
    if ($LASTEXITCODE -ne 0) { Stop-Script 'Mise à jour du dépôt Helm Grafana échouée.' }
    helm upgrade --install k6-operator grafana/k6-operator `
        --namespace k6-operator --create-namespace --wait --timeout 5m *> $null
    if ($LASTEXITCODE -ne 0) { Stop-Script 'Installation de k6 Operator échouée.' }

    $crdPrete = $false
    for ($i = 0; $i -lt 24; $i++) {
        kubectl get crd testruns.k6.io *> $null
        if ($LASTEXITCODE -eq 0) { $crdPrete = $true; break }
        Start-Sleep -Seconds 5
    }
    if (-not $crdPrete) { Stop-Script 'La CRD k6.io/TestRun n est pas devenue disponible.' }

    $manifestSource = Join-Path $RepoRoot 'k8s/app/k6-test-run.yaml'
    kubectl apply -f $manifestSource *> $null
    if ($LASTEXITCODE -ne 0) { Stop-Script 'Déploiement du ConfigMap/TestRun k6 échoué.' }
    Write-Ok 'k6 Operator installé ; TestRun lancé'
} else {
    Write-Etape '8/10 k6 Operator : ignoré (utilisez -AvecK6)'
}

# =============================================================================
#  9. Monitoring
# =============================================================================
if ($SansMonitoring) {
    Write-Etape '9/10 Monitoring : ignoré (-SansMonitoring)'
} else {
    Write-Etape '9/10 Monitoring (namespace monitoring) - quelques minutes au premier lancement'
    # Mot de passe Grafana : généré seulement à la première installation
    # (le Makefile conserve le secret existant si la variable est vide).
    kubectl -n monitoring get secret grafana-admin *> $null
    if ($LASTEXITCODE -ne 0) {
        $env:GRAFANA_ADMIN_PASSWORD = New-StrongSecret
    } else {
        Remove-Item Env:GRAFANA_ADMIN_PASSWORD -ErrorAction SilentlyContinue
    }
    Invoke-Make 'k8s/monitoring' 'install'
    Write-Ok 'Monitoring déployé'
}
if ($AvecHeadlamp) {
    Write-Etape '9/10 Headlamp (namespace kube-system)'
    Invoke-Make 'k8s/monitoring' 'install-headlamp'
    Write-Ok 'Headlamp déployé'
}

# =============================================================================
#  10. Accès aux interfaces
# =============================================================================
Write-Etape '10/10 Accès (tunnel et port-forwards en arrière-plan)'
Stop-ProcessusArrierePlan
$minikubeExe = (Get-Command minikube).Source
$kubectlExe  = (Get-Command kubectl).Source

Start-ArrierePlan $minikubeExe @('tunnel') | Out-Null
if (Get-ProcessusSurPort $PortDashboard) {
    Write-Alerte "Port $PortDashboard occupé par un autre programme : dashboard Kubernetes inaccessible."
} else {
    Start-ArrierePlan $kubectlExe @('proxy', "--port=$PortDashboard") | Out-Null
}

$interfaces = @()
foreach ($pf in $PortForwards | Where-Object { $GroupesActifs -contains $_.Groupe }) {
    # Les redirections vers ces services ont été arrêtées plus haut (y compris
    # celles ouvertes à la main) : un port encore occupé l'est par autre chose.
    if (Get-ProcessusSurPort $pf.Port) {
        Write-Alerte "Port $($pf.Port) occupé par un autre programme : $($pf.Nom) non redirigé."
        continue
    }
    Start-ArrierePlan $kubectlExe @('-n', $pf.Ns, 'port-forward', "svc/$($pf.Svc)", "$($pf.Port):$($pf.Cible)") | Out-Null
    $interfaces += $pf
}

$appOk = Wait-Url 'https://collector.localhost/' 90
if ($appOk) { Write-Ok 'Application joignable' } else { Write-Alerte "https://collector.localhost ne répond pas encore (minikube tunnel peut demander une autorisation du pare-feu)." }
if (Wait-Url "http://localhost:$PortDashboard/api/v1/namespaces/kubernetes-dashboard/services/http:kubernetes-dashboard:/proxy/" 60) {
    Write-Ok 'Dashboard Kubernetes joignable'
} else { Write-Alerte 'Dashboard Kubernetes ne répond pas encore.' }
foreach ($pf in $interfaces) {
    if (Wait-Url "http://localhost:$($pf.Port)/" 30) { Write-Ok "$($pf.Nom) joignable" } else { Write-Alerte "$($pf.Nom) ne répond pas encore." }
}

# -----------------------------------------------------------------------------
#  Récapitulatif
# -----------------------------------------------------------------------------
$dashboardUrl = "http://localhost:$PortDashboard/api/v1/namespaces/kubernetes-dashboard/services/http:kubernetes-dashboard:/proxy/"

Write-Host ''
Write-Host '=====================================================================' -ForegroundColor Green
Write-Host '  Collector.shop est démarré sur minikube'                              -ForegroundColor Green
Write-Host '=====================================================================' -ForegroundColor Green
Write-Host ''
Write-Host '  Application'
Write-Host '    Site web        https://collector.localhost   (connexion par le bouton du site)'
Write-Host '    API             https://collector.localhost/api'
Write-Host '    Compte Keycloak https://auth.collector.localhost/realms/collector/account'
if ($AvecK6) {
    Write-Host '    Test k6          kubectl -n collector get testrun, pods'
    Write-Host '                    Logs : kubectl -n collector logs -l k6_cr=collector-load-test'
}
if ($interfaces | Where-Object { $_.Groupe -eq 'Keycloak' }) {
    Write-Host '    Keycloak admin  http://localhost:8180/admin   (port-forward ; non publié par Traefik)'
    Write-Host '    Keycloak login  KEYCLOAK_ADMIN / KEYCLOAK_ADMIN_PASSWORD de docker\.env'
}
Write-Host '    CA locale       k8s\securite\collector-local-ca.crt (approuvée à l''étape 6)'
Write-Host ''
Write-Host '  Kubernetes'
Write-Host "    Dashboard       $dashboardUrl"
$headlamp = $interfaces | Where-Object { $_.Groupe -eq 'Headlamp' }
if ($headlamp) {
    # Jeton du compte de service créé par le chart (droits cluster-admin)
    $jeton = kubectl -n kube-system create token headlamp --duration=8h
    Write-Host "    Headlamp        http://localhost:$($headlamp.Port)   (menu Map = cartographie)"
    Write-Host "    Jeton Headlamp  $jeton"
    Write-Host '                    (valable 8 h ; nouveau jeton : kubectl -n kube-system create token headlamp)'
}
$argocd = $interfaces | Where-Object { $_.Groupe -eq 'ArgoCD' }
if ($argocd) {
    $p = kubectl -n argocd get secret argocd-initial-admin-secret -o jsonpath='{.data.password}' 2>$null
    Write-Host ''
    Write-Host '  GitOps'
    $portArgoCd = $argocd.Port
    Write-Host "    Argo CD         https://localhost:$portArgoCd   (certificat de la CA locale ; non publié par Traefik)"
    if ($p) {
        $motDePasseArgo = [Text.Encoding]::UTF8.GetString([Convert]::FromBase64String($p))
        Write-Host "    Argo CD login   admin / $motDePasseArgo"
    } else {
        Write-Host '    Argo CD login   admin / mot de passe déjà changé (Secret initial supprimé)'
    }
    Write-Host "    Branche suivie  $ArgoCDBranche"
}
$monitoring = @($interfaces | Where-Object { $_.Groupe -eq 'Monitoring' })
if ($monitoring.Count -gt 0) {
    Write-Host ''
    Write-Host '  Monitoring'
    foreach ($pf in $monitoring) {
        Write-Host ("    " + $pf.Nom.PadRight(15) + " http://localhost:" + $pf.Port)
    }
    $u = kubectl -n monitoring get secret grafana-admin -o jsonpath='{.data.admin-user}'
    $p = kubectl -n monitoring get secret grafana-admin -o jsonpath='{.data.admin-password}'
    $dec = { param($b) [Text.Encoding]::UTF8.GetString([Convert]::FromBase64String($b)) }
    $grafanaUser = & $dec $u
    $grafanaPassword = & $dec $p
    Write-Host "    Grafana login   $grafanaUser / $grafanaPassword"
    Write-Host '    Dashboards      Grafana > Dashboards > dossier Collector.shop'
    Write-Host '    Logs            Grafana > Explore > Loki : {namespace="collector"}'
}
Write-Host ''
Write-Host '  Le tunnel et les redirections tournent en arrière-plan.'
Write-Host '  Tout arrêter : powershell -ExecutionPolicy Bypass -File scripts\k8s-up.ps1 -Arreter'
Write-Host ''
