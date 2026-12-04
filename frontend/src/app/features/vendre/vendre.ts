import { HttpErrorResponse } from '@angular/common/http';
import { Component, effect, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';

import {
  Article,
  Categorie,
  ETATS,
  EtatArticle,
  formaterPrix,
  libelleEtat,
  versCentimes,
} from '../../shared/models/catalogue.model';
import { CatalogueApiService } from '../catalogue/catalogue-api.service';
import { messageErreur, ProfilStore } from '../profil/profil.store';

type Etat = { type: 'succes' | 'erreur'; message: string } | null;

/** Mise en vente et gestion de ses articles : réservé aux comptes vendeurs. */
@Component({
  selector: 'app-vendre',
  imports: [ReactiveFormsModule],
  templateUrl: './vendre.html',
  styleUrl: './vendre.scss',
})
export class Vendre {
  protected readonly store = inject(ProfilStore);
  private readonly api = inject(CatalogueApiService);
  private readonly fb = inject(NonNullableFormBuilder);

  protected readonly etats = ETATS;
  protected readonly categories = signal<Categorie[]>([]);
  protected readonly mesArticles = signal<Article[]>([]);
  protected readonly etat = signal<Etat>(null);
  protected readonly envoiEnCours = signal(false);

  protected readonly formaterPrix = formaterPrix;
  protected readonly libelleEtat = libelleEtat;

  protected readonly formulaire = this.fb.group({
    titre: ['', [Validators.required, Validators.minLength(3), Validators.maxLength(100)]],
    description: ['', [Validators.required, Validators.minLength(10), Validators.maxLength(2000)]],
    prix: ['', Validators.required],
    categorie: ['', Validators.required],
    etat: this.fb.control<EtatArticle | ''>('', Validators.required),
  });

  constructor() {
    if (!this.store.profil()) {
      this.store.charger();
    }
    this.api.categories().subscribe({ next: (c) => this.categories.set(c) });
    // La liste « mes articles » n'est demandée qu'une fois le rôle vendeur confirmé
    effect(() => {
      if (this.store.profil()?.estVendeur) {
        this.chargerMesArticles();
      }
    });
  }

  protected mettreEnVente(): void {
    this.etat.set(null);
    const valeur = this.formulaire.getRawValue();
    const prixCentimes = versCentimes(valeur.prix);
    if (this.formulaire.invalid || prixCentimes === null || prixCentimes < 1) {
      this.formulaire.markAllAsTouched();
      this.etat.set({ type: 'erreur', message: 'Vérifiez les champs du formulaire.' });
      return;
    }
    this.envoiEnCours.set(true);
    this.api
      .mettreEnVente({
        titre: valeur.titre.trim(),
        description: valeur.description.trim(),
        prixCentimes,
        categorie: valeur.categorie,
        etat: valeur.etat as EtatArticle,
      })
      .subscribe({
        next: (article) => {
          this.envoiEnCours.set(false);
          this.formulaire.reset();
          this.mesArticles.update((liste) => [article, ...liste]);
          this.etat.set({ type: 'succes', message: `« ${article.titre} » est en vente.` });
        },
        error: (e: HttpErrorResponse) => {
          this.envoiEnCours.set(false);
          this.etat.set({ type: 'erreur', message: messageAnnonce(e) });
        },
      });
  }

  protected retirer(article: Article): void {
    if (!confirm(`Retirer « ${article.titre} » de la vente ?`)) {
      return;
    }
    this.api.retirer(article.id).subscribe({
      next: () => this.chargerMesArticles(),
      error: (e: HttpErrorResponse) => this.etat.set({ type: 'erreur', message: messageErreur(e) }),
    });
  }

  protected champInvalide(nom: keyof typeof this.formulaire.controls): boolean {
    const champ = this.formulaire.controls[nom];
    return champ.touched && champ.invalid;
  }

  protected prixInvalide(): boolean {
    const champ = this.formulaire.controls.prix;
    const centimes = versCentimes(champ.value);
    return champ.touched && (centimes === null || centimes < 1);
  }

  private chargerMesArticles(): void {
    this.api.mesArticles().subscribe({ next: (a) => this.mesArticles.set(a) });
  }
}

/** Un 400 sur une annonce vient le plus souvent des coordonnées interdites. */
function messageAnnonce(e: HttpErrorResponse): string {
  return e.status === 400
    ? 'Annonce refusée : vérifiez les champs. Les coordonnées (email, téléphone, lien) sont interdites.'
    : messageErreur(e);
}
