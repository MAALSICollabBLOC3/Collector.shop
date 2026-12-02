import { Routes } from '@angular/router';
import { autoLoginPartialRoutesGuard } from 'angular-auth-oidc-client';

export const routes: Routes = [
  {
    path: '',
    title: 'Collector.shop : objets de collection entre particuliers',
    loadComponent: () => import('./features/accueil/accueil').then((m) => m.Accueil),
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
