import { Component, inject } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';

import { AuthService } from '../../core/auth.service';
import { Tema } from '../../core/tema';

@Component({
  selector: 'app-shell',
  imports: [RouterLink, RouterLinkActive, RouterOutlet],
  templateUrl: './shell.html',
  styleUrls: ['./shell.css', './shell-cuenta.css', './shell-secciones.css', './shell-tema.css'],
})
export class Shell {
  protected readonly auth = inject(AuthService);
  protected readonly tema = inject(Tema);
}
