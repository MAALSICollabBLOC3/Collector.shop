import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';

import { Article, Categorie, formaterPrix, libelleEtat } from '../../shared/models/catalogue.model';
import { RouterLink } from '@angular/router';
import { messageErreur } from '../profil/profil.store';
import { CatalogueApiService } from './catalogue-api.service';

/** Catalogue public : consultable sans compte (exigence du sujet). */
@Component({
  selector: 'app-catalogue',
  imports: [RouterLink],
  templateUrl: './catalogue.html',
  styleUrl: './catalogue.scss',
})
export class Catalogue {
  private readonly api = inject(CatalogueApiService);

  protected readonly categories = signal<Categorie[]>([]);
  protected readonly categorie = signal<string | null>(null);
  protected readonly articles = signal<Article[]>([]);
  protected readonly page = signal(0);
  protected readonly totalPages = signal(0);
  protected readonly chargement = signal(false);
  protected readonly erreur = signal<string | null>(null);

  protected readonly formaterPrix = formaterPrix;
  protected readonly libelleEtat = libelleEtat;

  constructor() {
    this.api.categories().subscribe({ next: (c) => this.categories.set(c) });
    this.charger();
  }

  protected choisirCategorie(code: string): void {
    this.categorie.set(code || null);
    this.page.set(0);
    this.charger();
  }

  protected allerALaPage(page: number): void {
    this.page.set(page);
    this.charger();
  }

  protected charger(): void {
    this.chargement.set(true);
    this.erreur.set(null);
    this.api.articles(this.categorie(), this.page()).subscribe({
      next: (resultat) => {
        this.articles.set(resultat.contenu);
        this.totalPages.set(resultat.totalPages);
        this.chargement.set(false);
      },
      error: (e: HttpErrorResponse) => {
        this.erreur.set(messageErreur(e));
        this.chargement.set(false);
      },
    });
  }
}
