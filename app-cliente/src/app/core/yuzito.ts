import { Component, input } from '@angular/core';

/** Cómo está el Yuzito según el momento de la mesa o del pedido. */
export type AnimoYuzito = 'aburrido' | 'jugando' | 'cobrar' | 'camino' | 'contento';

/**
 * El personaje de YUZU (diseño del dueño): aburrido cuando la mesa está libre, jugando mientras se atiende, con su
 * ticket cuando toca cobrar, en moto si va en camino y contento cuando ya se entregó. Solo adorno: no lo leen los
 * lectores de pantalla. Las animaciones se apagan si el equipo pide menos movimiento.
 */
@Component({
  selector: 'app-yuzito',
  templateUrl: './yuzito.html',
  styleUrl: './yuzito.css',
})
export class Yuzito {
  readonly animo = input.required<AnimoYuzito>();
}
