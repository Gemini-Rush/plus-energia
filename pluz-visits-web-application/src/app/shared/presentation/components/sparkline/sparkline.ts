import { Component, computed, input } from '@angular/core';

/** Tiny trend line; the last point is marked. */
@Component({
  selector: 'app-sparkline',
  template: `
    <svg viewBox="0 0 100 32" [attr.width]="width()" height="32" aria-hidden="true">
      <polyline [attr.points]="points()" fill="none" [attr.stroke]="color()" stroke-width="2"
                stroke-linejoin="round" stroke-linecap="round" vector-effect="non-scaling-stroke" />
      @if (last(); as p) {
        <circle [attr.cx]="p.x" [attr.cy]="p.y" r="2.6" [attr.fill]="color()" />
      }
    </svg>`,
})
export class Sparkline {
  readonly values = input<number[]>([]);
  readonly color = input('#1b4db1');
  readonly width = input(96);

  private readonly coords = computed(() => {
    const v = this.values();
    if (v.length < 2) return [] as { x: number; y: number }[];
    const min = Math.min(...v);
    const range = Math.max(...v) - min || 1;
    return v.map((value, i) => ({ x: Math.round((i * 96) / (v.length - 1)) + 2, y: Math.round((28 - ((value - min) / range) * 24) * 10) / 10 }));
  });
  protected readonly points = computed(() => this.coords().map((p) => `${p.x},${p.y}`).join(' '));
  protected readonly last = computed(() => this.coords().at(-1) ?? null);
}
