import { Component } from '@angular/core';
import { RouterOutlet } from '@angular/router';

import { Header } from './core/layout/header/header';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet, Header],
  template: `
    <a href="#contenu" class="lien-evitement">Aller au contenu</a>
    <app-header />
    <main id="contenu" tabindex="-1">
      <router-outlet />
    </main>
  `,
})
export class App {}
