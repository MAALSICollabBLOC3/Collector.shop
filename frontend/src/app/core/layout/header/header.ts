import { Component, computed, DestroyRef, effect, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { catchError, of, switchMap, timer } from 'rxjs';
import { RouterLink, RouterLinkActive } from '@angular/router';

import { SessionService } from '../../auth/session.service';
import { ProfilStore } from '../../../features/profil/profil.store';
import { ChatApiService } from '../../../features/chat/chat-api.service';

@Component({
  selector: 'app-header',
  imports: [RouterLink, RouterLinkActive],
  templateUrl: './header.html',
  styleUrl: './header.scss',
})
export class Header {
  protected readonly session = inject(SessionService);
  private readonly store = inject(ProfilStore);
  private readonly chat = inject(ChatApiService);
  private readonly destroyRef = inject(DestroyRef);
  protected readonly messagesNonLus = signal(0);

  /** Pseudo dès qu'il est chargé, sinon prénom Keycloak */
  protected readonly nomAffiche = computed(
    () => this.store.profil()?.pseudo ?? this.session.prenom() ?? '',
  );

  /** Lien « Vendre » réservé aux comptes vendeurs */
  protected readonly estVendeur = computed(() => this.store.profil()?.estVendeur ?? false);

  constructor() {
    timer(0, 15000).pipe(
      switchMap(() => this.session.connecte() ? this.chat.nombreNonLus() : of({ count: 0 })),
      catchError(() => of({ count: 0 })),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe(({ count }) => this.messagesNonLus.set(count));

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
