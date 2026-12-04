import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { APP_CONFIG } from '../../core/config/app-config';
import { CatalogueApiService } from './catalogue-api.service';

describe('CatalogueApiService', () => {
  let service: CatalogueApiService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        {
          provide: APP_CONFIG,
          useValue: { apiUrl: 'http://gateway/api', oidc: { authority: '', clientId: '' } },
        },
      ],
    });
    service = TestBed.inject(CatalogueApiService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('liste les articles d’une catégorie, page par page', () => {
    service.articles('vinyles', 2).subscribe();
    const requete = http.expectOne((r) => r.url === 'http://gateway/api/catalogue/articles');

    expect(requete.request.method).toBe('GET');
    expect(requete.request.params.get('categorie')).toBe('vinyles');
    expect(requete.request.params.get('page')).toBe('2');
  });

  it('liste tous les articles sans filtre de catégorie', () => {
    service.articles(null, 0).subscribe();
    const requete = http.expectOne((r) => r.url === 'http://gateway/api/catalogue/articles');

    expect(requete.request.params.has('categorie')).toBe(false);
  });

  it('met un article en vente', () => {
    const demande = {
      titre: 'Air Jordan 1',
      description: 'Paire portée deux fois.',
      prixCentimes: 18990,
      categorie: 'baskets',
      etat: 'TRES_BON' as const,
    };
    service.mettreEnVente(demande).subscribe();
    const requete = http.expectOne('http://gateway/api/catalogue/articles');

    expect(requete.request.method).toBe('POST');
    expect(requete.request.body).toEqual(demande);
  });

  it('retire un article', () => {
    service.retirer('abc').subscribe();
    expect(http.expectOne('http://gateway/api/catalogue/articles/abc').request.method).toBe('DELETE');
  });
});
