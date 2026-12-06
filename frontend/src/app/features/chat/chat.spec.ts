import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { WritableSignal } from '@angular/core';
import { ActivatedRoute, convertToParamMap, ParamMap } from '@angular/router';
import { BehaviorSubject, of, throwError } from 'rxjs';

import {
  ChatApiService,
  ChatConversation,
  ChatMessage,
  ChatMessagesPage,
  SendChatMessageResponse,
} from './chat-api.service';
import { Chat } from './chat';

const CONVERSATION: ChatConversation = {
  id: 'conversation-1',
  articleId: 'article-1',
  articleTitle: 'Vinyle rare',
  lastActivityAt: '2026-12-06T10:00:00Z',
  unreadCount: 2,
  currentUserIsSeller: false,
};

const MESSAGE: ChatMessage = {
  id: 'message-1',
  content: 'Bonjour, votre article est-il disponible ?',
  sentAt: '2026-12-06T10:01:00Z',
  mine: true,
};

const PAGE: ChatMessagesPage = {
  messages: [MESSAGE],
  page: 0,
  size: 50,
  hasNext: false,
};

const ACCEPTED: SendChatMessageResponse = {
  accepted: true,
  warning: null,
  detectedTypes: [],
  message: MESSAGE,
};

interface ChatViewModel {
  conversations: WritableSignal<ChatConversation[]>;
  selection: WritableSignal<ChatConversation | null>;
  messages: WritableSignal<ChatMessage[]>;
  brouillon: WritableSignal<string>;
  chargement: WritableSignal<boolean>;
  envoiEnCours: WritableSignal<boolean>;
  erreur: WritableSignal<string | null>;
  avertissement: WritableSignal<string | null>;
  chargerConversations(): void;
  demarrerConversation(articleId: string): void;
  selectionner(conversation: ChatConversation): void;
  envoyer(): void;
}

describe('Chat', () => {
  let fixture: ComponentFixture<Chat>;
  let routeParams: BehaviorSubject<ParamMap>;

  const api = {
    conversations: vi.fn(),
    ouvrir: vi.fn(),
    messages: vi.fn(),
    envoyer: vi.fn(),
  };

  const vm = (): ChatViewModel => fixture.componentInstance as unknown as ChatViewModel;

  beforeEach(async () => {
    vi.clearAllMocks();
    routeParams = new BehaviorSubject(convertToParamMap({}));

    api.conversations.mockReturnValue(of([CONVERSATION]));
    api.ouvrir.mockReturnValue(of(CONVERSATION));
    api.messages.mockReturnValue(of(PAGE));
    api.envoyer.mockReturnValue(of(ACCEPTED));

    await TestBed.configureTestingModule({
      imports: [Chat],
      providers: [
        { provide: ChatApiService, useValue: api },
        { provide: ActivatedRoute, useValue: { queryParamMap: routeParams.asObservable() } },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(Chat);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
  });

  afterEach(() => {
    fixture?.destroy();
  });

  it('charge et affiche la liste des conversations avec les non-lus', () => {
    const page = fixture.nativeElement as HTMLElement;

    expect(api.conversations).toHaveBeenCalledOnce();
    expect(vm().conversations()).toEqual([CONVERSATION]);
    expect(page.textContent).toContain('Vinyle rare');
    expect(page.textContent).toContain('2 non lu(s)');
  });

  it('ouvre automatiquement la conversation liée au paramètre article', async () => {
    routeParams.next(convertToParamMap({ article: 'article-42' }));
    await fixture.whenStable();
    fixture.detectChanges();

    expect(api.ouvrir).toHaveBeenCalledWith('article-42');
    expect(vm().selection()?.id).toBe(CONVERSATION.id);
    expect(api.messages).toHaveBeenCalledWith(CONVERSATION.id);
    expect(vm().messages()).toEqual(PAGE.messages);
  });

  it('affiche une erreur explicite quand le chargement de la liste échoue', () => {
    api.conversations.mockReturnValue(throwError(() => new Error('offline')));
    vm().chargerConversations();

    expect(vm().erreur()).toContain('Impossible de charger vos conversations');
  });

  it('explique qu’un vendeur ne peut pas initier une conversation', () => {
    api.ouvrir.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 403 })));
    vm().demarrerConversation('article-1');

    expect(vm().chargement()).toBe(false);
    expect(vm().erreur()).toContain('Seul un acheteur');
  });

  it('explique qu’un article retiré ne peut plus être contacté', () => {
    api.ouvrir.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 404 })));
    vm().demarrerConversation('article-1');

    expect(vm().erreur()).toContain("Cet article n'est plus disponible");
  });

  it('affiche une erreur générique si Catalogue ne répond pas', () => {
    api.ouvrir.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 503 })));
    vm().demarrerConversation('article-1');

    expect(vm().erreur()).toContain('Impossible de démarrer la conversation');
  });

  it('charge l’historique et remet les non-lus à zéro à la sélection', () => {
    vm().selectionner(CONVERSATION);

    expect(vm().selection()?.id).toBe(CONVERSATION.id);
    expect(vm().messages()).toEqual(PAGE.messages);
    expect(vm().chargement()).toBe(false);
    expect(vm().conversations()[0].unreadCount).toBe(0);
  });

  it('affiche une erreur quand l’historique ne peut pas être chargé', () => {
    api.messages.mockReturnValue(throwError(() => new Error('offline')));
    vm().selectionner(CONVERSATION);

    expect(vm().chargement()).toBe(false);
    expect(vm().erreur()).toContain("Impossible de charger l'historique");
  });

  it('envoie un message accepté, ajoute la réponse et vide le brouillon', () => {
    vm().selection.set(CONVERSATION);
    vm().brouillon.set('  Bonjour  ');
    api.envoyer.mockReturnValue(of(ACCEPTED));

    vm().envoyer();

    expect(api.envoyer).toHaveBeenCalledWith(CONVERSATION.id, 'Bonjour');
    expect(vm().messages()).toContain(MESSAGE);
    expect(vm().brouillon()).toBe('');
    expect(vm().envoiEnCours()).toBe(false);
    expect(api.conversations).toHaveBeenCalledTimes(2);
  });

  it('affiche l’avertissement renvoyé pour un message refusé', () => {
    api.envoyer.mockReturnValue(of({
      accepted: false,
      warning: 'Coordonnées personnelles interdites',
      detectedTypes: ['EMAIL'],
      message: null,
    }));
    vm().selection.set(CONVERSATION);
    vm().brouillon.set('mail@example.fr');

    vm().envoyer();

    expect(vm().avertissement()).toBe('Coordonnées personnelles interdites');
    expect(vm().envoiEnCours()).toBe(false);
    expect(vm().brouillon()).toBe('mail@example.fr');
  });

  it('affiche le détail de modération renvoyé avec une réponse HTTP 422', () => {
    api.envoyer.mockReturnValue(throwError(() => new HttpErrorResponse({
      status: 422,
      error: { warning: 'Votre e-mail a été détecté.' },
    })));
    vm().selection.set(CONVERSATION);
    vm().brouillon.set('mail obfusqué');

    vm().envoyer();

    expect(vm().avertissement()).toBe('Votre e-mail a été détecté.');
    expect(vm().erreur()).toBe(null);
    expect(vm().envoiEnCours()).toBe(false);
  });

  it('affiche une erreur générique si l’envoi échoue pour une autre raison', () => {
    api.envoyer.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 500 })));
    vm().selection.set(CONVERSATION);
    vm().brouillon.set('Bonjour');

    vm().envoyer();

    expect(vm().erreur()).toContain("Le message n'a pas pu être envoyé");
    expect(vm().envoiEnCours()).toBe(false);
  });

  it('ignore l’envoi si aucune conversation ou aucun texte n’est sélectionné', () => {
    vm().selection.set(null);
    vm().brouillon.set('Bonjour');
    vm().envoyer();

    vm().selection.set(CONVERSATION);
    vm().brouillon.set('   ');
    vm().envoyer();

    expect(api.envoyer).not.toHaveBeenCalled();
  });

  it('n’envoie pas deux messages simultanément', () => {
    vm().selection.set(CONVERSATION);
    vm().brouillon.set('Bonjour');
    vm().envoiEnCours.set(true);

    vm().envoyer();

    expect(api.envoyer).not.toHaveBeenCalled();
  });
});
