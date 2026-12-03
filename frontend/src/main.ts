import { bootstrapApplication } from '@angular/platform-browser';
import { creerAppConfig } from './app/app.config';
import { App } from './app/app';
import { chargerConfig } from './app/core/config/app-config';

// La configuration (adresses de l'API et de Keycloak) est chargée avant le démarrage.
chargerConfig()
  .then((config) => bootstrapApplication(App, creerAppConfig(config)))
  .catch((erreur) => console.error(erreur));
