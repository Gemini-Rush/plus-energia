import { Component, computed, input } from '@angular/core';

/**
 * Half-circle gauge of customer presence. The amber tick marks the 80 % goal and the faint one the 10 % baseline.
 */
@Component({
  selector: 'app-presence-gauge',
  styles: `
    svg { display: block; width: 100%; height: auto; }
    .value { font-size: 46px; font-weight: 700; letter-spacing: -0.03em; fill: currentColor; }
    .unit { font-size: 22px; font-weight: 600; fill: currentColor; }
    .caption { font-size: 12px; fill: currentColor; opacity: .72; }
  `,
  template: `
    <svg viewBox="0 0 260 150" role="img" [attr.aria-label]="aria()">
      <path d="M30 130A100 100 0 0 1 230 130" fill="none" stroke="currentColor" stroke-opacity=".14" stroke-width="16"
            stroke-linecap="round" pathLength="100" />
      <path d="M30 130A100 100 0 0 1 230 130" fill="none" [attr.stroke]="fill()" stroke-width="16" stroke-linecap="round"
            pathLength="100" [attr.stroke-dasharray]="dash()" />
      <line [attr.x1]="tick(goal()).x1" [attr.y1]="tick(goal()).y1" [attr.x2]="tick(goal()).x2" [attr.y2]="tick(goal()).y2"
            stroke="#f5a623" stroke-width="3.5" stroke-linecap="round" />
      <line [attr.x1]="tick(baseline()).x1" [attr.y1]="tick(baseline()).y1" [attr.x2]="tick(baseline()).x2"
            [attr.y2]="tick(baseline()).y2" stroke="currentColor" stroke-opacity=".5" stroke-width="2" stroke-linecap="round" />
      <text x="130" y="114" text-anchor="middle"><tspan class="value">{{ value() ?? '—' }}</tspan>@if (value() !== null) {<tspan class="unit" dx="2">%</tspan>}</text>
      <text x="130" y="138" text-anchor="middle" class="caption">clientes en casa al llegar</text>
    </svg>`,
})
export class PresenceGauge {
  readonly value = input<number | null>(null);
  readonly goal = input(80);
  readonly baseline = input(10);
  readonly fill = input('#f5a623');

  protected readonly dash = computed(() => `${Math.max(0, Math.min(100, this.value() ?? 0))} 100`);
  protected readonly aria = computed(() =>
    this.value() === null ? 'Aún no hay visitas cerradas' : `Presencia del cliente ${this.value()} por ciento, meta ${this.goal()} por ciento`);

  /** Radial tick crossing the arc at `pct`. */
  protected tick(pct: number) {
    const angle = Math.PI * (1 - pct / 100);
    const cx = 130, cy = 130;
    return {
      x1: Math.round((cx + 86 * Math.cos(angle)) * 10) / 10, y1: Math.round((cy - 86 * Math.sin(angle)) * 10) / 10,
      x2: Math.round((cx + 114 * Math.cos(angle)) * 10) / 10, y2: Math.round((cy - 114 * Math.sin(angle)) * 10) / 10,
    };
  }
}
