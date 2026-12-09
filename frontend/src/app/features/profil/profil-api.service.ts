import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import { APP_CONFIG } from '../../core/config/app-config';
import { JetonPublicite, ModifierProfil, Profil } from '../../shared/models/profil.model';

/** Appels au service clients, via la gateway. Le token est ajouté par l'intercepteur. */
@Injectable({ providedIn: 'root' })
export class ProfilApiService {
  private readonly http = inject(HttpClient);
  private readonly url = `${inject(APP_CONFIG).apiUrl}/clients/me`;

  monProfil(): Observable<Profil> {
    return this.http.get<Profil>(this.url);
  }

  modifierProfil(demande: ModifierProfil): Observable<Profil> {
    return this.http.put<Profil>(this.url, demande);
  }

  modifierInterets(interets: string[]): Observable<Profil> {
    return this.http.put<Profil>(`${this.url}/interets`, { interets });
  }

  modifierConsentementPublicite(autorise: boolean): Observable<Profil> {
    return this.http.put<Profil>(`${this.url}/consentement-publicite`, { autorise });
  }

  /** Jeton court réservé à une intégration partenaire après consentement explicite. */
  creerJetonPublicite(): Observable<JetonPublicite> {
    return this.http.post<JetonPublicite>(`${this.url}/jeton-publicite`, {});
  }
}
