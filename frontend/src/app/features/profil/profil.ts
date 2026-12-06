import { DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, effect, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';

import { CATEGORIES, REGLE_PSEUDO } from '../../shared/models/profil.model';
import { messageErreur, ProfilStore } from './profil.store';

type Etat = { type: 'succes' | 'erreur'; message: string } | null;

@Component({
  selector: 'app-profil',
  imports: [ReactiveFormsModule, DatePipe],
  templateUrl: './profil.html',
  styleUrl: './profil.scss',
})
export class Profil {
  protected readonly store = inject(ProfilStore);
  private readonly fb = inject(NonNullableFormBuilder);

  protected readonly categories = CATEGORIES;

  protected readonly formulaire = this.fb.group({
    pseudo: ['', [Validators.required, Validators.pattern(REGLE_PSEUDO)]],
    prenom: ['', Validators.maxLength(100)],
    nom: ['', Validators.maxLength(100)],
    langue: this.fb.control<'fr' | 'en'>('fr', Validators.required),
  });

  protected readonly interetsChoisis = signal<ReadonlySet<string>>(new Set());
  protected readonly consentementPubliciteChoisi = signal(false);

  protected readonly etatProfil = signal<Etat>(null);
  protected readonly etatInterets = signal<Etat>(null);
  protected readonly etatConsentementPublicite = signal<Etat>(null);
  protected readonly envoiEnCours = signal(false);

  constructor() {
    if (!this.store.profil()) {
      this.store.charger();
    }
    // Remplit les contrôles quand le profil arrive (ou change).
    effect(() => {
      const profil = this.store.profil();
      if (profil) {
        this.formulaire.reset({
          pseudo: profil.pseudo,
          prenom: profil.prenom ?? '',
          nom: profil.nom ?? '',
          langue: profil.langue,
        });
        this.interetsChoisis.set(new Set(profil.interets));
        this.consentementPubliciteChoisi.set(profil.consentementPublicite);
      }
    });
  }

  protected enregistrerProfil(): void {
    this.etatProfil.set(null);
    if (this.formulaire.invalid) {
      this.formulaire.markAllAsTouched();
      return;
    }
    const valeur = this.formulaire.getRawValue();
    this.envoiEnCours.set(true);
    this.store
      .modifierProfil({
        pseudo: valeur.pseudo.trim(),
        prenom: valeur.prenom.trim() || null,
        nom: valeur.nom.trim() || null,
        langue: valeur.langue,
      })
      .subscribe({
        next: () => this.terminer(this.etatProfil, 'Profil enregistré.'),
        error: (e: HttpErrorResponse) => this.echouer(this.etatProfil, e),
      });
  }

  protected basculerInteret(code: string, coche: boolean): void {
    const suivant = new Set(this.interetsChoisis());
    if (coche) {
      suivant.add(code);
    } else {
      suivant.delete(code);
    }
    this.interetsChoisis.set(suivant);
  }

  protected enregistrerInterets(): void {
    this.etatInterets.set(null);
    this.envoiEnCours.set(true);
    this.store.modifierInterets([...this.interetsChoisis()]).subscribe({
      next: () => this.terminer(this.etatInterets, "Centres d'intérêt enregistrés."),
      error: (e: HttpErrorResponse) => this.echouer(this.etatInterets, e),
    });
  }

  protected basculerConsentementPublicite(autorise: boolean): void {
    this.consentementPubliciteChoisi.set(autorise);
  }

  protected enregistrerConsentementPublicite(): void {
    this.etatConsentementPublicite.set(null);
    this.envoiEnCours.set(true);
    this.store.modifierConsentementPublicite(this.consentementPubliciteChoisi()).subscribe({
      next: (profil) => {
        this.consentementPubliciteChoisi.set(profil.consentementPublicite);
        this.terminer(
          this.etatConsentementPublicite,
          profil.consentementPublicite
            ? 'Votre consentement est enregistré. Vous pouvez le retirer à tout moment.'
            : 'Votre consentement a été retiré.',
        );
      },
      error: (e: HttpErrorResponse) => this.echouer(this.etatConsentementPublicite, e),
    });
  }

  protected erreurPseudo(): string | null {
    const champ = this.formulaire.controls.pseudo;
    if (!champ.touched || champ.valid) {
      return null;
    }
    return champ.hasError('required')
      ? 'Le pseudo est obligatoire.'
      : '3 à 30 caractères : lettres, chiffres, « _ » ou « - ». Pas d’email ni de numéro de téléphone.';
  }

  private terminer(etat: typeof this.etatProfil, message: string): void {
    this.envoiEnCours.set(false);
    etat.set({ type: 'succes', message });
  }

  private echouer(etat: typeof this.etatProfil, e: HttpErrorResponse): void {
    this.envoiEnCours.set(false);
    etat.set({ type: 'erreur', message: messageErreur(e) });
  }
}
