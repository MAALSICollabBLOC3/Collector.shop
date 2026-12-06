import { Routes } from '@angular/router';
import { autoLoginPartialRoutesGuard } from 'angular-auth-oidc-client';

export const routes: Routes = [
  {
    path: '',
    title: 'Collector.shop : objets de collection entre particuliers',
    loadComponent: () => import('./features/accueil/accueil').then((m) => m.Accueil),
  },
  {
    path: 'catalogue',
    title: 'Catalogue | Collector.shop',
    // Public : consultable sans compte
    loadComponent: () => import('./features/catalogue/catalogue').then((m) => m.Catalogue),
  },
  {
    path: 'vendre',
    title: 'Vendre un article | Collector.shop',
    canActivate: [autoLoginPartialRoutesGuard],
    loadComponent: () => import('./features/vendre/vendre').then((m) => m.Vendre),
  },
  {
    path: 'chat',
    title: 'Messagerie | Collector.shop',
    canActivate: [autoLoginPartialRoutesGuard],
    loadComponent: () => import('./features/chat/chat').then((m) => m.Chat),
  },
  {
    path: 'profil',
    title: 'Mon profil | Collector.shop',
    // Non connecté : redirection automatique vers la page de connexion
    canActivate: [autoLoginPartialRoutesGuard],
    loadComponent: () => import('./features/profil/profil').then((m) => m.Profil),
  },
  { path: '**', redirectTo: '' },
];
