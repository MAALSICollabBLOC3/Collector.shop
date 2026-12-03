import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import { App } from './app';
import { SessionService } from './core/auth/session.service';
import { ProfilStore } from './features/profil/profil.store';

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
