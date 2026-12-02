import { computed, inject, Injectable } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { OidcSecurityService } from 'angular-auth-oidc-client';
import { map } from 'rxjs';

/** État de connexion exposé sous forme de signaux, pour les composants. */
@Injectable({ providedIn: 'root' })
export class SessionService {
  private readonly oidc = inject(OidcSecurityService);

  readonly connecte = toSignal(this.oidc.isAuthenticated$.pipe(map((r) => r.isAuthenticated)), {
    initialValue: false,
  });

  private readonly utilisateur = toSignal(this.oidc.userData$.pipe(map((r) => r.userData)), {
    initialValue: null,
  });

  /** Prénom issu de Keycloak, affiché en attendant le pseudo */
  readonly prenom = computed(() => (this.utilisateur()?.given_name as string | undefined) ?? null);

  seConnecter(): void {
    this.oidc.authorize();
  }

  seDeconnecter(): void {
    this.oidc.logoff().subscribe();
  }
}
