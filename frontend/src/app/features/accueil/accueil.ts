import { Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';

import { SessionService } from '../../core/auth/session.service';

@Component({
  selector: 'app-accueil',
  imports: [RouterLink],
  template: `
    <section class="intro" aria-labelledby="titre-accueil">
      <h1 id="titre-accueil">Les objets de collection qui ravivent les souvenirs</h1>
      <p>
        Baskets en édition limitée, posters dédicacés, figurines originales, cassettes vidéo…
        Achetez et vendez entre particuliers, en toute confiance : chaque article est contrôlé
        et le paiement passe toujours par la plateforme.
      </p>

      @if (session.connecte()) {
        <a routerLink="/profil" class="bouton">Compléter mon profil</a>
      } @else {
        <button type="button" class="bouton" (click)="session.seConnecter()">
          Créer un compte ou se connecter
        </button>
      }
    </section>

    <section aria-labelledby="titre-catalogue" class="carte">
      <h2 id="titre-catalogue">Catalogue</h2>
      <p>Parcourez les objets mis en vente par les collectionneurs, sans même créer de compte.</p>
      <a routerLink="/catalogue" class="bouton">Voir le catalogue</a>
    </section>
  `,
  styles: `
    .intro {
      max-width: 42rem;
      margin-bottom: 2rem;
    }
    h1 {
      font-size: clamp(1.6rem, 4vw, 2.4rem);
      line-height: 1.2;
    }
  `,
})
export class Accueil {
  protected readonly session = inject(SessionService);
}
