// =============================================================================
// CI alternative Jenkins de Collector.shop : builds et tests de tous les composants.
// Exécutée par le Jenkins local lancé avec scripts/jenkins-up.ps1 (voir docs/cicd.md).
//
// Périmètre volontairement réduit : la CI officielle reste GitHub Actions
// (.github/workflows/pipeline.yml), qui fait EN PLUS la sécurité (Gitleaks, Trivy,
// CodeQL), la Quality Gate Sonar, les images, le bout en bout et la publication.
//
//   ┌─ Services Java : clients → catalogue → chat → gateway (./mvnw -B verify)
//   └─ Frontend      : npm ci → tests → build de production
//
// Les services Java passent l'un après l'autre : ils partagent le même cache Maven
// (~/.m2), qui n'est pas fait pour des téléchargements simultanés.
// =============================================================================
pipeline {
  agent any

  environment {
    JAVA_HOME = '/opt/jdk-25'
    PATH = "/opt/jdk-25/bin:/opt/node/bin:${env.PATH}"
  }

  options {
    timeout(time: 45, unit: 'MINUTES')
    disableConcurrentBuilds(abortPrevious: true) // un nouveau commit annule le build en cours
    timestamps()
    buildDiscarder(logRotator(numToKeepStr: '20'))
  }

  stages {
    stage('Builds et tests') {
      parallel {
        stage('Services Java') {
          stages {
            stage('clients')   { steps { dir('services/clients')   { sh './mvnw -B verify' } } }
            stage('catalogue') { steps { dir('services/catalogue') { sh './mvnw -B verify' } } }
            stage('chat')      { steps { dir('services/chat')      { sh './mvnw -B verify' } } }
            stage('gateway')   { steps { dir('gateway')            { sh './mvnw -B verify' } } }
          }
        }
        stage('Frontend') {
          steps {
            dir('frontend') {
              sh 'npm ci --no-audit --no-fund'
              sh 'npx ng test --watch=false'
              sh 'npx ng build --configuration production'
            }
          }
        }
      }
    }
  }

  post {
    always {
      // Résultats des tests Java affichés dans Jenkins (onglet Test Result)
      junit allowEmptyResults: true, testResults: '**/target/surefire-reports/*.xml'
    }
  }
}
