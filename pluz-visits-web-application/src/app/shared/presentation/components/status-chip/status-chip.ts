import { Component, computed, input } from '@angular/core';
import { STATUS_LABELS, statusColors, AppointmentStatus } from '../../../domain/model/appointment-status';

@Component({
  selector: 'app-status-chip',
  template: `<span class="chip" [style.color]="colors().fg" [style.background]="colors().bg">{{ text() }}</span>`,
})
export class StatusChip {
  readonly status = input.required<string>();
  readonly label = input<string | null>(null);
  protected readonly colors = computed(() => statusColors(this.status()));
  protected readonly text = computed(() => this.label() ?? STATUS_LABELS[this.status() as AppointmentStatus] ?? this.status());
}
