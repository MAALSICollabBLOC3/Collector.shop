import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';

import { Profil } from '../../shared/models/profil.model';
import { CatalogueApiService } from '../catalogue/catalogue-api.service';
import { ProfilStore } from '../profil/profil.store';
import { Vendre } from './vendre';

const PROFIL: Profil = {
  id: '1',
  pseudo: 'victor-vend',
  prenom: 'Victor',
  nom: 'Vendeur',
  email: 'vendeur@collector.test',
  langue: 'fr',
  interets: [],
  roles: ['ACHETEUR', 'VENDEUR'],
  estVendeur: true,
  dateInscription: '2026-12-01T10:00:00Z',
  consentementPublicite: false,
  dateConsentementPublicite: null,
};

describe('Vendre', () => {
  const store = {
    profil: signal<Profil | null>(PROFIL),
    chargement: signal(false),
    charger: vi.fn(),
  };
  const api = {
    categories: vi.fn(() => of([{ code: 'baskets', libelle: 'Baskets en édition limitée' }])),
    mesArticles: vi.fn(() => of([])),
    mettreEnVente: vi.fn(),
    retirer: vi.fn(),
  };

  beforeEach(() => {
    vi.clearAllMocks();
    store.profil.set(PROFIL);
    TestBed.configureTestingModule({
      imports: [Vendre],
      providers: [
        { provide: ProfilStore, useValue: store },
        { provide: CatalogueApiService, useValue: api },
      ],
    });
  });

  async function afficher() {
    const fixture = TestBed.createComponent(Vendre);
    await fixture.whenStable();
    fixture.detectChanges();
    return { fixture, page: fixture.nativeElement as HTMLElement };
  }

  function saisir(page: HTMLElement, selecteur: string, valeur: string) {
    const champ = page.querySelector<HTMLInputElement | HTMLSelectElement>(selecteur)!;
    champ.value = valeur;
    champ.dispatchEvent(new Event(champ.tagName === 'SELECT' ? 'change' : 'input'));
  }

  it('indique à un simple acheteur qu’il ne peut pas vendre', async () => {
    store.profil.set({ ...PROFIL, roles: ['ACHETEUR'], estVendeur: false });
    const { page } = await afficher();

    expect(page.textContent).toContain("n'a pas encore le statut de vendeur");
    expect(page.querySelector('form')).toBeNull();
    expect(api.mesArticles).not.toHaveBeenCalled();
  });

  it('envoie le prix en centimes', async () => {
    api.mettreEnVente.mockReturnValue(
      of({ id: '9', titre: 'Air Jordan 1', prixCentimes: 18990, statut: 'EN_VENTE' }),
    );
    const { fixture, page } = await afficher();
    saisir(page, '#titre', 'Air Jordan 1');
    saisir(page, '#description', 'Paire portée deux fois, boîte d’origine.');
    saisir(page, '#prix', '189,90');
    saisir(page, '#categorie-annonce', 'baskets');
    saisir(page, '#etat', 'TRES_BON');
    page.querySelector<HTMLFormElement>('form')!.dispatchEvent(new Event('submit'));
    fixture.detectChanges();

    expect(api.mettreEnVente).toHaveBeenCalledWith({
      titre: 'Air Jordan 1',
      description: 'Paire portée deux fois, boîte d’origine.',
      prixCentimes: 18990,
      categorie: 'baskets',
      etat: 'TRES_BON',
    });
    expect(page.textContent).toContain('est en vente');
  });

  it('n’envoie rien si le prix est invalide', async () => {
    const { page } = await afficher();
    saisir(page, '#titre', 'Air Jordan 1');
    saisir(page, '#description', 'Paire portée deux fois, boîte d’origine.');
    saisir(page, '#prix', 'gratuit');
    saisir(page, '#categorie-annonce', 'baskets');
    saisir(page, '#etat', 'NEUF');
    page.querySelector<HTMLFormElement>('form')!.dispatchEvent(new Event('submit'));

    expect(api.mettreEnVente).not.toHaveBeenCalled();
  });
});
