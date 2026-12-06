import { HttpErrorResponse } from '@angular/common/http';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { of, throwError } from 'rxjs';

import { Profil as ProfilModele, REGLE_PSEUDO } from '../../shared/models/profil.model';
import { Profil } from './profil';
import { messageErreur, ProfilStore } from './profil.store';

const PROFIL: ProfilModele = {
  id: '1',
  pseudo: 'alice-collec',
  prenom: 'Alice',
  nom: 'Acheteuse',
  email: 'acheteur@collector.test',
  langue: 'fr',
  interets: ['baskets'],
  roles: ['ACHETEUR'],
  estVendeur: false,
  dateInscription: '2026-12-01T10:00:00Z',
  consentementPublicite: false,
  dateConsentementPublicite: null,
};

describe('Profil', () => {
  const store = {
    profil: signal<ProfilModele | null>(PROFIL),
    chargement: signal(false),
    erreur: signal<string | null>(null),
    charger: vi.fn(),
    modifierProfil: vi.fn(),
    modifierInterets: vi.fn(),
    modifierConsentementPublicite: vi.fn(),
  };

  beforeEach(() => {
    vi.clearAllMocks();
    store.profil.set(PROFIL);
    TestBed.configureTestingModule({
      imports: [Profil],
      providers: [{ provide: ProfilStore, useValue: store }],
    });
  });

  async function afficher() {
    const fixture = TestBed.createComponent(Profil);
    await fixture.whenStable();
    return { fixture, page: fixture.nativeElement as HTMLElement };
  }

  function saisirPseudo(page: HTMLElement, valeur: string) {
    const champ = page.querySelector<HTMLInputElement>('#pseudo')!;
    champ.value = valeur;
    champ.dispatchEvent(new Event('input'));
  }

  it('pré-remplit le formulaire avec le profil', async () => {
    const { page } = await afficher();

    expect(page.querySelector<HTMLInputElement>('#pseudo')!.value).toBe('alice-collec');
    expect(page.querySelector<HTMLInputElement>('#interet-baskets')!.checked).toBe(true);
    expect(page.querySelector<HTMLInputElement>('#consentement-publicite')!.checked).toBe(false);
  });

  it('refuse un pseudo contenant un email sans rien envoyer au serveur', async () => {
    const { fixture, page } = await afficher();

    saisirPseudo(page, 'alice@mail.fr');
    page.querySelector<HTMLFormElement>('form')!.dispatchEvent(new Event('submit'));
    await fixture.whenStable();

    expect(store.modifierProfil).not.toHaveBeenCalled();
    expect(page.querySelector('#pseudo-erreur')?.textContent).toContain('Pas d’email');
    expect(page.querySelector('#pseudo')?.getAttribute('aria-invalid')).toBe('true');
  });

  it('enregistre un profil valide et annonce le succès', async () => {
    store.modifierProfil.mockReturnValue(of(PROFIL));
    const { fixture, page } = await afficher();

    saisirPseudo(page, 'alice-2');
    page.querySelector<HTMLFormElement>('form')!.dispatchEvent(new Event('submit'));
    await fixture.whenStable();

    expect(store.modifierProfil).toHaveBeenCalledWith(
      expect.objectContaining({ pseudo: 'alice-2', langue: 'fr' }),
    );
    expect(page.textContent).toContain('Profil enregistré.');
  });

  it('n active pas la publicité personnalisée sans choix explicite', async () => {
    const { page } = await afficher();

    expect(page.querySelector<HTMLInputElement>('#consentement-publicite')!.checked).toBe(false);
    expect(page.textContent).toContain('désactivée par défaut');
    expect(store.modifierConsentementPublicite).not.toHaveBeenCalled();
  });

  it('enregistre explicitement le consentement publicitaire', async () => {
    const profilAvecConsentement = { ...PROFIL, consentementPublicite: true,
      dateConsentementPublicite: '2026-12-06T10:00:00Z' };
    store.modifierConsentementPublicite.mockReturnValue(of(profilAvecConsentement));
    const { fixture, page } = await afficher();

    page.querySelector<HTMLInputElement>('#consentement-publicite')!.click();
    page.querySelector<HTMLButtonElement>('[aria-labelledby="titre-publicite"] .bouton')!.click();
    await fixture.whenStable();

    expect(store.modifierConsentementPublicite).toHaveBeenCalledWith(true);
    expect(page.textContent).toContain('Votre consentement est enregistré');
    expect(page.querySelector<HTMLInputElement>('#consentement-publicite')!.checked).toBe(true);
  });

  it('affiche un message clair si le pseudo est déjà pris', async () => {
    store.modifierProfil.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 409 })));
    const { fixture, page } = await afficher();

    page.querySelector<HTMLFormElement>('form')!.dispatchEvent(new Event('submit'));
    await fixture.whenStable();

    expect(page.textContent).toContain('Ce pseudo est déjà utilisé');
  });

  it('envoie les centres d’intérêt cochés', async () => {
    store.modifierInterets.mockReturnValue(of(PROFIL));
    const { fixture, page } = await afficher();

    page.querySelector<HTMLInputElement>('#interet-vinyles')!.click();
    page.querySelector<HTMLButtonElement>('[aria-labelledby="titre-interets"] .bouton')!.click();
    await fixture.whenStable();

    expect(store.modifierInterets).toHaveBeenCalledWith(
      expect.arrayContaining(['baskets', 'vinyles']),
    );
  });
});

describe('Règles partagées avec le backend', () => {
  it('le pseudo suit la même règle que le service clients', () => {
    expect(REGLE_PSEUDO.test('alice-collec')).toBe(true);
    expect(REGLE_PSEUDO.test('alice@mail.fr')).toBe(false);
    expect(REGLE_PSEUDO.test('julie0612345678')).toBe(false);
    expect(REGLE_PSEUDO.test('ab')).toBe(false);
  });

  it('chaque erreur HTTP donne un message compréhensible', () => {
    expect(messageErreur(new HttpErrorResponse({ status: 0 }))).toContain('injoignable');
    expect(messageErreur(new HttpErrorResponse({ status: 409 }))).toContain('déjà utilisé');
  });
});
