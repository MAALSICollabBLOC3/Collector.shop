import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { APP_CONFIG } from '../../core/config/app-config';
import { ProfilApiService } from './profil-api.service';

describe('ProfilApiService', () => {
  let service: ProfilApiService;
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
    service = TestBed.inject(ProfilApiService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('lit le profil via la gateway', () => {
    service.monProfil().subscribe();
    expect(http.expectOne('http://gateway/api/clients/me').request.method).toBe('GET');
  });

  it('enregistre le consentement publicitaire de manière explicite', () => {
    service.modifierConsentementPublicite(true).subscribe();
    const requete = http.expectOne('http://gateway/api/clients/me/consentement-publicite');

    expect(requete.request.method).toBe('PUT');
    expect(requete.request.body).toEqual({ autorise: true });
  });

  it('demande un jeton temporaire uniquement pour le parcours authentifié', () => {
    service.creerJetonPublicite().subscribe();
    const requete = http.expectOne('http://gateway/api/clients/me/jeton-publicite');

    expect(requete.request.method).toBe('POST');
    expect(requete.request.body).toEqual({});
  });

  it('envoie les centres d’intérêt au format attendu par le service', () => {
    service.modifierInterets(['baskets', 'vinyles']).subscribe();
    const requete = http.expectOne('http://gateway/api/clients/me/interets');

    expect(requete.request.method).toBe('PUT');
    expect(requete.request.body).toEqual({ interets: ['baskets', 'vinyles'] });
  });
});
