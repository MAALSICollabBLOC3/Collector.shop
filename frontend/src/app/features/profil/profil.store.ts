import { HttpErrorResponse } from '@angular/common/http';
import { inject, Injectable, signal } from '@angular/core';
import { Observable, tap } from 'rxjs';

import { ModifierProfil, Profil } from '../../shared/models/profil.model';
import { ProfilApiService } from './profil-api.service';

/**
 * Profil de la personne connectée, partagé par l'en-tête (pseudo affiché)
 * et la page "Mon profil". Chargé une fois, mis à jour après chaque modification.
 */
@Injectable({ providedIn: 'root' })
export class ProfilStore {
  private readonly api = inject(ProfilApiService);

  readonly profil = signal<Profil | null>(null);
  readonly chargement = signal(false);
  readonly erreur = signal<string | null>(null);

  charger(): void {
    if (this.chargement()) {
      return;
    }
    this.chargement.set(true);
    this.erreur.set(null);
    this.api.monProfil().subscribe({
      next: (profil) => {
        this.profil.set(profil);
        this.chargement.set(false);
      },
      error: (e: HttpErrorResponse) => {
        this.erreur.set(messageErreur(e));
        this.chargement.set(false);
      },
    });
  }

  modifierProfil(demande: ModifierProfil): Observable<Profil> {
    return this.api.modifierProfil(demande).pipe(tap((p) => this.profil.set(p)));
  }

  modifierInterets(interets: string[]): Observable<Profil> {
    return this.api.modifierInterets(interets).pipe(tap((p) => this.profil.set(p)));
  }

  modifierConsentementPublicite(autorise: boolean): Observable<Profil> {
    return this.api.modifierConsentementPublicite(autorise).pipe(tap((p) => this.profil.set(p)));
  }

  vider(): void {
    this.profil.set(null);
  }
}

/** Traduit une erreur HTTP en message compréhensible par l'utilisateur. */
export function messageErreur(e: HttpErrorResponse): string {
  switch (e.status) {
    case 0:
      return 'Le service est injoignable. Vérifiez votre connexion et réessayez.';
    case 400:
      return 'Certaines informations sont invalides.';
    case 401:
      return 'Votre session a expiré. Reconnectez-vous.';
    case 403:
      return "Vous n'avez pas accès à cette ressource.";
    case 409:
      return 'Ce pseudo est déjà utilisé. Choisissez-en un autre.';
    default:
      return 'Une erreur inattendue est survenue. Réessayez plus tard.';
  }
}
