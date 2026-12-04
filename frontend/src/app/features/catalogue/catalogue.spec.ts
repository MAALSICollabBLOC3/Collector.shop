import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';

import { Article } from '../../shared/models/catalogue.model';
import { Catalogue } from './catalogue';
import { CatalogueApiService } from './catalogue-api.service';

const ARTICLE: Article = {
  id: '1',
  titre: 'Air Jordan 1 Chicago',
  description: 'Paire portée deux fois.',
  prixCentimes: 18990,
  categorie: 'baskets',
  categorieLibelle: 'Baskets en édition limitée',
  vendeurPseudo: 'Julie92',
  etat: 'TRES_BON',
  statut: 'EN_VENTE',
  creeLe: '2026-12-04T10:00:00Z',
  modifieLe: '2026-12-04T10:00:00Z',
};

describe('Catalogue', () => {
  const api = {
    categories: vi.fn(() => of([{ code: 'baskets', libelle: 'Baskets en édition limitée' }])),
    articles: vi.fn(() => of({ contenu: [ARTICLE], page: 0, taille: 12, totalElements: 1, totalPages: 1 })),
  };

  beforeEach(() => {
    vi.clearAllMocks();
    TestBed.configureTestingModule({
      imports: [Catalogue],
      providers: [{ provide: CatalogueApiService, useValue: api }],
    });
  });

  async function afficher() {
    const fixture = TestBed.createComponent(Catalogue);
    await fixture.whenStable();
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  it('affiche les articles en vente avec leur prix en euros', async () => {
    const page = await afficher();

    expect(page.textContent).toContain('Air Jordan 1 Chicago');
    expect(page.textContent).toContain('189,90');
    expect(page.textContent).toContain('Très bon état');
    expect(page.textContent).toContain('Vendu par Julie92');
  });

  it("affiche un vendeur générique tant que son pseudo n'est pas connu", async () => {
    api.articles.mockReturnValueOnce(
      of({ contenu: [{ ...ARTICLE, vendeurPseudo: null }], page: 0, taille: 12, totalElements: 1, totalPages: 1 }),
    );
    const page = await afficher();

    expect(page.textContent).toContain('Vendu par un membre Collector');
  });

  it('filtre par catégorie et revient à la première page', async () => {
    const page = await afficher();
    const liste = page.querySelector<HTMLSelectElement>('#categorie')!;
    liste.value = 'baskets';
    liste.dispatchEvent(new Event('change'));

    expect(api.articles).toHaveBeenLastCalledWith('baskets', 0);
  });
});
