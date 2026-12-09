import { HttpClient, HttpHeaders, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { map, Observable, shareReplay, switchMap } from 'rxjs';
import { APP_CONFIG } from '../../core/config/app-config';

export interface ChatConversation {
  id: string;
  articleId: string;
  articleTitle: string;
  lastActivityAt: string;
  unreadCount: number;
  currentUserIsSeller: boolean;
}
export interface ChatMessage {
  id: string;
  content: string;
  sentAt: string;
  mine: boolean;
}
export interface ChatMessagesPage {
  messages: ChatMessage[];
  page: number;
  size: number;
  hasNext: boolean;
}
export interface SendChatMessageResponse {
  accepted: boolean;
  warning: string | null;
  detectedTypes: Array<'EMAIL' | 'PHONE'>;
  message: ChatMessage | null;
}
export interface ChatUnreadCount { count: number; }

@Injectable({ providedIn: 'root' })
export class ChatApiService {
  private readonly http = inject(HttpClient);
  private readonly url = `${inject(APP_CONFIG).apiUrl}/chat`;
  private csrfToken$?: Observable<string>;

  conversations(): Observable<ChatConversation[]> {
    return this.http.get<ChatConversation[]>(`${this.url}/conversations`);
  }

  ouvrir(articleId: string): Observable<ChatConversation> {
    return this.postWithCsrf<ChatConversation>('/conversations', { articleId });
  }

  messages(conversationId: string, page = 0, size = 50): Observable<ChatMessagesPage> {
    const params = new HttpParams().set('page', page).set('size', size);
    return this.http.get<ChatMessagesPage>(`${this.url}/conversations/${conversationId}/messages`, { params });
  }

  envoyer(conversationId: string, content: string): Observable<SendChatMessageResponse> {
    return this.postWithCsrf<SendChatMessageResponse>(
      `/conversations/${conversationId}/messages`,
      { content },
    );
  }

  nombreNonLus(): Observable<ChatUnreadCount> {
    return this.http.get<ChatUnreadCount>(`${this.url}/unread-count`);
  }

  private postWithCsrf<T>(path: string, body: unknown): Observable<T> {
    return this.getCsrfToken().pipe(
      switchMap((token) => this.http.post<T>(`${this.url}${path}`, body, {
        headers: new HttpHeaders().set('X-XSRF-TOKEN', token),
        // API_URL utilise un port d'origine distinct du frontend en développement.
        // Le cookie CSRF doit donc être envoyé explicitement avec la requête.
        withCredentials: true,
      })),
    );
  }

  private getCsrfToken(): Observable<string> {
    if (!this.csrfToken$) {
      this.csrfToken$ = this.http.get<{ token: string }>(`${this.url}/csrf`, {
        withCredentials: true,
      }).pipe(
        map((response) => response.token),
        shareReplay({ bufferSize: 1, refCount: false }),
      );
    }
    return this.csrfToken$;
  }
}
