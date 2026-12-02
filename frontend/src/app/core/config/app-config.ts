import { InjectionToken } from '@angular/core';

/**
 * Configuration lue au démarrage dans /config.json (et non compilée dans l'application) :
 * la même image Docker peut ainsi servir en local, en recette ou sur Kubernetes,
 * seul ce fichier change.
 */
export interface AppConfig {
  /** URL de base de l'API, via la gateway (ex. http://localhost:8080/api) */
  apiUrl: string;
  oidc: {
    /** Realm Keycloak (ou tout autre fournisseur OpenID Connect) */
    authority: string;
    clientId: string;
  };
}

export const APP_CONFIG = new InjectionToken<AppConfig>('APP_CONFIG');

export async function chargerConfig(url = '/config.json'): Promise<AppConfig> {
  const reponse = await fetch(url, { cache: 'no-store' });
  if (!reponse.ok) {
    throw new Error(`Configuration introuvable (${url} : HTTP ${reponse.status})`);
  }
  return (await reponse.json()) as AppConfig;
}
