import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';

import { App } from './app';
import { SessionService } from './core/auth/session.service';
import { ProfilStore } from './features/profil/profil.store';
import { ChatApiService } from './features/chat/chat-api.service';

describe('App', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [App],
      providers: [
        provideRouter([]),
        {
          provide: SessionService,
          useValue: { connecte: signal(false), prenom: signal(null), seConnecter: () => {} },
        },
        { provide: ProfilStore, useValue: { profil: signal(null), charger: () => {} } },
        { provide: ChatApiService, useValue: { nombreNonLus: () => of({ count: 0 }) } },
      ],
    }).compileComponents();
  });

  it('affiche un lien d’évitement et une zone de contenu principale (accessibilité)', async () => {
    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();
    const page = fixture.nativeElement as HTMLElement;

    expect(page.querySelector('a.lien-evitement')?.getAttribute('href')).toBe('#contenu');
    expect(page.querySelector('main#contenu')).toBeTruthy();
  });
});
