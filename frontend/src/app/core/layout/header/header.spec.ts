import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { SessionService } from '../../auth/session.service';
import { ProfilStore } from '../../../features/profil/profil.store';
import { Header } from './header';
import { ChatApiService } from '../../../features/chat/chat-api.service';
import { of } from 'rxjs';

describe('Header', () => {
  const connecte = signal(false);
  const session = {
    connecte,
    prenom: signal<string | null>('Alice'),
    seConnecter: vi.fn(),
    seDeconnecter: vi.fn(),
  };
  const store = {
    profil: signal<{ pseudo: string } | null>(null),
    charger: vi.fn(),
    vider: vi.fn(),
  };

  beforeEach(() => {
    connecte.set(false);
    store.profil.set(null);
    vi.clearAllMocks();
    TestBed.configureTestingModule({
      imports: [Header],
      providers: [
        provideRouter([]),
        { provide: SessionService, useValue: session },
        { provide: ProfilStore, useValue: store },
        { provide: ChatApiService, useValue: { nombreNonLus: vi.fn(() => of({ count: 0 })) } },
      ],
    });
  });

  it('propose de se connecter à un visiteur', async () => {
    const fixture = TestBed.createComponent(Header);
    await fixture.whenStable();
    const bouton = (fixture.nativeElement as HTMLElement).querySelector('button');

    expect(bouton?.textContent).toContain('Se connecter');
    bouton?.click();
    expect(session.seConnecter).toHaveBeenCalled();
  });

  it('charge le profil et affiche le pseudo une fois connecté', async () => {
    connecte.set(true);
    const fixture = TestBed.createComponent(Header);
    await fixture.whenStable();
    expect(store.charger).toHaveBeenCalled();

    store.profil.set({ pseudo: 'alice-collec' });
    await fixture.whenStable();
    const page = fixture.nativeElement as HTMLElement;

    expect(page.textContent).toContain('Bonjour alice-collec');
    expect(page.textContent).toContain('Mon profil');
  });
});
