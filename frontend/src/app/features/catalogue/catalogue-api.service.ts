import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';

import { APP_CONFIG } from '../../core/config/app-config';
import { Article, ArticleDemande, Categorie, PageArticles } from '../../shared/models/catalogue.model';

/**
 * Appels au service catalogue, via la gateway. La consultation est publique ;
 * pour la gestion de ses articles, le token est ajouté par l'intercepteur.
 */
@Injectable({ providedIn: 'root' })
export class CatalogueApiService {
  private readonly http = inject(HttpClient);
  private readonly url = `${inject(APP_CONFIG).apiUrl}/catalogue`;

  categories(): Observable<Categorie[]> {
    return this.http.get<Categorie[]>(`${this.url}/categories`);
  }

  articles(categorie: string | null, page: number, taille = 12): Observable<PageArticles> {
    let params = new HttpParams().set('page', page).set('taille', taille);
    if (categorie) {
      params = params.set('categorie', categorie);
    }
    return this.http.get<PageArticles>(`${this.url}/articles`, { params });
  }

  mesArticles(): Observable<Article[]> {
    return this.http.get<Article[]>(`${this.url}/mes-articles`);
  }

  mettreEnVente(demande: ArticleDemande): Observable<Article> {
    return this.http.post<Article>(`${this.url}/articles`, demande);
  }

  retirer(id: string): Observable<void> {
    return this.http.delete<void>(`${this.url}/articles/${id}`);
  }
}
