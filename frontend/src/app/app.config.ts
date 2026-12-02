import { ApplicationConfig, provideBrowserGlobalErrorListeners } from '@angular/core';
import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { provideRouter, withComponentInputBinding } from '@angular/router';
import { authInterceptor, LogLevel, provideAuth, withAppInitializerAuthCheck } from 'angular-auth-oidc-client';

import { routes } from './app.routes';
import { APP_CONFIG, AppConfig } from './core/config/app-config';

export function creerAppConfig(config: AppConfig): ApplicationConfig {
  const origine = window.location.origin;

  return {
    providers: [
      provideBrowserGlobalErrorListeners(),
      provideRouter(routes, withComponentInputBinding()),
      { provide: APP_CONFIG, useValue: config },

      // Connexion OpenID Connect (Authorization Code + PKCE). Librairie générique :
      // passer de Keycloak à Auth0 ne demande que de changer config.json.
      provideAuth(
        {
          config: {
            authority: config.oidc.authority,
            clientId: config.oidc.clientId,
            redirectUrl: `${origine}/`,
            postLogoutRedirectUri: `${origine}/`,
            responseType: 'code',
            // Pas de "offline_access" : pas de jeton de longue durée stocké dans le navigateur
            scope: 'openid profile email',
            // Renouvellement automatique du token (durée de vie : 5 min) avant expiration
            silentRenew: true,
            useRefreshToken: true,
            renewTimeBeforeTokenExpiresInSeconds: 30,
            ignoreNonceAfterRefresh: true,
            // Le token n'est ajouté QU'AUX appels vers notre API, jamais vers un autre site
            secureRoutes: [config.apiUrl],
            logLevel: LogLevel.Warn,
          },
        },
        // Au démarrage : traite le retour de Keycloak ou restaure la session existante
        withAppInitializerAuthCheck(),
      ),
      provideHttpClient(withInterceptors([authInterceptor()])),
    ],
  };
}
