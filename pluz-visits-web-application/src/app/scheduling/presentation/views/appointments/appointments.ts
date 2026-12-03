import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { AppointmentsStore } from '../../../application/appointments.store';
import { Appointment } from '../../../domain/model/appointment.entity';
import { TechnicianPicker } from '../../components/technician-picker/technician-picker';
import { StatusChip } from '../../../../shared/presentation/components/status-chip/status-chip';
import { EmptyState } from '../../../../shared/presentation/components/empty-state/empty-state';
import { LANGUAGES, ZONES, zoneColor } from '../../../../shared/domain/model/zone';
import { addDays, initials, shortDate, todayIso, windowLabel } from '../../../../shared/presentation/utils/format';

interface DayGroup {
  date: string;
  title: string;
  items: Appointment[];
}

@Component({
  selector: 'app-appointments',
  imports: [FormsModule, RouterLink, TechnicianPicker, StatusChip, EmptyState],
  templateUrl: './appointments.html',
  styleUrl: './appointments.css',
})
export class Appointments {
  protected readonly store = inject(AppointmentsStore);
  protected readonly zones = ZONES;
  protected readonly languages = LANGUAGES;
  protected readonly initials = initials;
  protected readonly windowLabel = windowLabel;
  protected readonly zoneColor = zoneColor;

  /** Appointments grouped by visit day: "Hoy", "Mañana" or the date. */
  protected readonly groups = computed<DayGroup[]>(() => {
    const today = todayIso();
    const tomorrow = addDays(today, 1);
    const map = new Map<string, Appointment[]>();
    for (const a of this.store.visible()) {
      const key = a.visitDate ?? '';
      map.set(key, [...(map.get(key) ?? []), a]);
    }
    return [...map.entries()]
      .sort(([a], [b]) => a.localeCompare(b))
      .map(([date, items]) => ({
        date,
        title: date === today ? `Hoy, ${shortDate(date)}` : date === tomorrow ? `Mañana, ${shortDate(date)}` : shortDate(date),
        items,
      }));
  });

  protected readonly hasFilters = computed(() => !!this.store.zone() || !!this.store.language() || !!this.store.search());

  protected readonly confirmingBulk = signal(false);

  protected async approveSuggested(): Promise<void> {
    this.confirmingBulk.set(false);
    await this.store.assignSuggested();
  }

  protected clearFilters(): void {
    this.store.zone.set(null);
    this.store.language.set(null);
    this.store.search.set('');
  }

  protected assign(a: Appointment): void {
    void this.store.assign(a.id);
  }
}
