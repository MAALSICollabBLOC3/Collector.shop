import { Component, computed, effect, inject } from '@angular/core';
import { RouterLink, RouterLinkActive } from '@angular/router';

import { SessionService } from '../../auth/session.service';
import { ProfilStore } from '../../../features/profil/profil.store';

@Component({
  selector: 'app-header',
  imports: [RouterLink, RouterLinkActive],
  templateUrl: './header.html',
  styleUrl: './header.scss',
})
export class Header {
  protected readonly session = inject(SessionService);
  private readonly store = inject(ProfilStore);

  /** Pseudo dès qu'il est chargé, sinon prénom Keycloak */
  protected readonly nomAffiche = computed(
    () => this.store.profil()?.pseudo ?? this.session.prenom() ?? '',
  );

  /** Lien « Vendre » réservé aux comptes vendeurs */
  protected readonly estVendeur = computed(() => this.store.profil()?.estVendeur ?? false);

  constructor() {
    // Dès la connexion, on charge le profil (et on le crée côté serveur à la 1re visite)
    effect(() => {
      if (this.session.connecte() && !this.store.profil()) {
        this.store.charger();
      }
    });
  }

  protected seDeconnecter(): void {
    this.store.vider();
    this.session.seDeconnecter();
  }
}
