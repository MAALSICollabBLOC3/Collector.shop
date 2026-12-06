import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { APP_CONFIG } from '../../core/config/app-config';
import { ChatApiService } from './chat-api.service';

describe('ChatApiService', () => {
  let api: ChatApiService;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: APP_CONFIG, useValue: { apiUrl: 'https://collector.test/api', oidc: { authority: '', clientId: '' } } },
      ],
    });
    api = TestBed.inject(ChatApiService);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('liste les conversations de la session connectée', () => {
    api.conversations().subscribe((items) => expect(items).toEqual([]));
    const request = http.expectOne('https://collector.test/api/chat/conversations');
    expect(request.request.method).toBe('GET');
    request.flush([]);
  });

  it('ouvre une conversation à partir du seul identifiant article', () => {
    api.ouvrir('article-1').subscribe();
    const csrf = http.expectOne('https://collector.test/api/chat/csrf');
    expect(csrf.request.method).toBe('GET');
    expect(csrf.request.withCredentials).toBe(true);
    csrf.flush({ token: 'csrf-test-token' });

    const request = http.expectOne('https://collector.test/api/chat/conversations');
    expect(request.request.method).toBe('POST');
    expect(request.request.withCredentials).toBe(true);
    expect(request.request.headers.get('X-XSRF-TOKEN')).toBe('csrf-test-token');
    expect(request.request.body).toEqual({ articleId: 'article-1' });
    expect(request.request.body.sellerId).toBeUndefined();
    request.flush({ id: 'conversation-1' });
  });

  it('récupère un historique paginé', () => {
    api.messages('conversation-1', 1, 25).subscribe();
    const request = http.expectOne((req) =>
      req.url === 'https://collector.test/api/chat/conversations/conversation-1/messages'
      && req.params.get('page') === '1' && req.params.get('size') === '25');
    expect(request.request.method).toBe('GET');
    request.flush({ messages: [], page: 1, size: 25, hasNext: false });
  });

  it('envoie le texte uniquement au service Chat', () => {
    api.envoyer('conversation-1', 'Bonjour').subscribe();
    const csrf = http.expectOne('https://collector.test/api/chat/csrf');
    csrf.flush({ token: 'csrf-test-token' });

    const request = http.expectOne('https://collector.test/api/chat/conversations/conversation-1/messages');
    expect(request.request.method).toBe('POST');
    expect(request.request.withCredentials).toBe(true);
    expect(request.request.headers.get('X-XSRF-TOKEN')).toBe('csrf-test-token');
    expect(request.request.body).toEqual({ content: 'Bonjour' });
    request.flush({ accepted: true, warning: null, detectedTypes: [], message: null });
  });

  it('récupère le compteur de messages non lus', () => {
    api.nombreNonLus().subscribe((result) => expect(result.count).toBe(2));
    const request = http.expectOne('https://collector.test/api/chat/unread-count');
    request.flush({ count: 2 });
  });
});
