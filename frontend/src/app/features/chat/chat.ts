import { DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute } from '@angular/router';
import { catchError, interval, of, switchMap } from 'rxjs';
import {
  ChatApiService,
  ChatConversation,
  ChatMessage,
  SendChatMessageResponse,
} from './chat-api.service';

@Component({
  selector: 'app-chat',
  imports: [DatePipe],
  templateUrl: './chat.html',
  styleUrl: './chat.scss',
})
export class Chat {
  private readonly api = inject(ChatApiService);
  private readonly route = inject(ActivatedRoute);
  private readonly destroyRef = inject(DestroyRef);

  protected readonly conversations = signal<ChatConversation[]>([]);
  protected readonly selection = signal<ChatConversation | null>(null);
  protected readonly messages = signal<ChatMessage[]>([]);
  protected readonly brouillon = signal('');
  protected readonly chargement = signal(false);
  protected readonly envoiEnCours = signal(false);
  protected readonly erreur = signal<string | null>(null);
  protected readonly avertissement = signal<string | null>(null);

  constructor() {
    this.chargerConversations();
    this.route.queryParamMap.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((params) => {
      const articleId = params.get('article');
      if (articleId) this.demarrerConversation(articleId);
    });

    // Rafraîchit l'historique actif et les badges des conversations non sélectionnées.
    interval(7000).pipe(
      switchMap(() => {
        const conversation = this.selection();
        return conversation ? this.api.messages(conversation.id) : of(null);
      }),
      catchError(() => of(null)),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe((page) => {
      if (page) this.messages.set(page.messages);
    });

    interval(15000).pipe(
      switchMap(() => this.api.conversations()),
      catchError(() => of(null)),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe((items) => {
      if (items) this.conversations.set(items);
    });
  }

  protected chargerConversations(): void {
    this.erreur.set(null);
    this.api.conversations().subscribe({
      next: (items) => this.conversations.set(items),
      error: () => this.erreur.set('Impossible de charger vos conversations. Réessayez.'),
    });
  }

  protected demarrerConversation(articleId: string): void {
    this.chargement.set(true);
    this.erreur.set(null);
    this.api.ouvrir(articleId).subscribe({
      next: (conversation) => {
        this.chargement.set(false);
        this.ajouterOuActualiserConversation(conversation);
        this.selectionner(conversation);
      },
      error: (error: HttpErrorResponse) => {
        this.chargement.set(false);
        this.erreur.set(error.status === 403
          ? 'Seul un acheteur peut contacter le vendeur de cet article.'
          : error.status === 404
            ? "Cet article n'est plus disponible."
            : 'Impossible de démarrer la conversation pour le moment.');
      },
    });
  }

  protected selectionner(conversation: ChatConversation): void {
    this.selection.set(conversation);
    this.avertissement.set(null);
    this.chargement.set(true);
    this.api.messages(conversation.id).subscribe({
      next: (page) => {
        this.messages.set(page.messages);
        this.chargement.set(false);
        this.conversations.update((current) => current.map((item) =>
          item.id === conversation.id ? { ...item, unreadCount: 0 } : item));
      },
      error: () => {
        this.chargement.set(false);
        this.erreur.set("Impossible de charger l'historique de cette conversation.");
      },
    });
  }

  protected envoyer(): void {
    const conversation = this.selection();
    const content = this.brouillon().trim();
    if (!conversation || !content || this.envoiEnCours()) return;

    this.envoiEnCours.set(true);
    this.avertissement.set(null);
    this.api.envoyer(conversation.id, content).subscribe({
      next: (response) => this.terminerEnvoi(response),
      error: (error: HttpErrorResponse) => {
        const response = error.error as Partial<SendChatMessageResponse> | null;
        if (error.status === 422) {
          this.avertissement.set(response?.warning
            ?? "Votre message contient des coordonnées personnelles interdites. Continuez vos échanges sur Collector.shop.");
        } else {
          this.erreur.set("Le message n'a pas pu être envoyé. Réessayez.");
        }
        this.envoiEnCours.set(false);
      },
    });
  }

  private terminerEnvoi(response: SendChatMessageResponse): void {
    this.envoiEnCours.set(false);
    if (!response.accepted) {
      this.avertissement.set(response.warning ?? 'Message bloqué par la modération.');
      return;
    }
    if (response.message) this.messages.update((items) => [...items, response.message!]);
    this.brouillon.set('');
    this.chargerConversations();
  }

  private ajouterOuActualiserConversation(conversation: ChatConversation): void {
    this.conversations.update((items) => [
      conversation,
      ...items.filter((item) => item.id !== conversation.id),
    ]);
  }
}
