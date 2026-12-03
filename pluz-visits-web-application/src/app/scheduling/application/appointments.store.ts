import { computed, inject, Injectable, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { NotificationsApi } from '../../communications/infrastructure/notifications-api';
import { apiErrorMessage } from '../../shared/infrastructure/api-error';
import { addDays, todayIso } from '../../shared/presentation/utils/format';
import { Appointment } from '../domain/model/appointment.entity';
import { TechnicianSuggestion } from '../domain/model/technician-suggestion.entity';
import { AppointmentsApi } from '../infrastructure/appointments-api';

export interface BulkAssignmentResult {
  assigned: number;
  skipped: number;
}

export interface AssignmentResult {
  appointment: Appointment;
  message: string | null;
}

/** Appointments confirmed by the assistant that still need a technician. */
@Injectable({ providedIn: 'root' })
export class AppointmentsStore {
  private readonly api = inject(AppointmentsApi);
  private readonly notificationsApi = inject(NotificationsApi);

  /** Days ahead shown in "Citas por asignar". */
  static readonly HORIZON_DAYS = 14;

  private readonly toAssignSignal = signal<Appointment[]>([]);
  private readonly notContactedSignal = signal<Appointment[]>([]);
  private readonly loadingSignal = signal(false);
  private readonly loadedSignal = signal(false);
  private readonly errorSignal = signal<string | null>(null);
  private readonly suggestionsSignal = signal<Record<number, TechnicianSuggestion[]>>({});
  private readonly selectedSignal = signal<Record<number, number>>({});
  private readonly assigningSignal = signal<number | null>(null);
  private readonly lastAssignmentSignal = signal<AssignmentResult | null>(null);
  private readonly bulkRunningSignal = signal(false);
  private readonly bulkResultSignal = signal<BulkAssignmentResult | null>(null);

  readonly zone = signal<string | null>(null);
  readonly language = signal<string | null>(null);
  readonly search = signal('');

  readonly loading = this.loadingSignal.asReadonly();
  readonly loaded = this.loadedSignal.asReadonly();
  readonly error = this.errorSignal.asReadonly();
  readonly suggestions = this.suggestionsSignal.asReadonly();
  readonly selected = this.selectedSignal.asReadonly();
  readonly assigning = this.assigningSignal.asReadonly();
  readonly lastAssignment = this.lastAssignmentSignal.asReadonly();
  readonly notContacted = this.notContactedSignal.asReadonly();
  readonly bulkRunning = this.bulkRunningSignal.asReadonly();
  readonly bulkResult = this.bulkResultSignal.asReadonly();

  readonly unassignedCount = computed(() => this.toAssignSignal().length);

  readonly visible = computed(() => {
    const query = normalize(this.search());
    return this.toAssignSignal().filter(
      (a) =>
        (!this.zone() || a.address.zone === this.zone()) &&
        (!this.language() || a.customer.language === this.language()) &&
        (!query || normalize(`${a.customer.fullName} ${a.address.street} ${a.requestNumber}`).includes(query)),
    );
  });

  async load(): Promise<void> {
    this.loadingSignal.set(true);
    try {
      const today = todayIso();
      const [toAssign, notContacted] = await Promise.all([
        firstValueFrom(this.api.search({ from: today, to: addDays(today, AppointmentsStore.HORIZON_DAYS),
          status: ['CONFIRMADO', 'REPROGRAMADO'], assigned: false })),
        firstValueFrom(this.api.search({ status: ['NO_CONTACTADO'] })),
      ]);
      this.toAssignSignal.set(toAssign);
      this.notContactedSignal.set(notContacted);
      this.errorSignal.set(null);
      this.loadedSignal.set(true);
      toAssign.forEach((a) => {
        if (!this.suggestionsSignal()[a.id]) void this.loadSuggestions(a.id);
      });
    } catch (error) {
      this.errorSignal.set(apiErrorMessage(error, 'No se pudieron cargar las citas.'));
    } finally {
      this.loadingSignal.set(false);
    }
  }

  async loadSuggestions(appointmentId: number): Promise<void> {
    try {
      const options = await firstValueFrom(this.api.suggestions(appointmentId));
      this.suggestionsSignal.update((s) => ({ ...s, [appointmentId]: options }));
      if (!this.selectedSignal()[appointmentId] && options.length) this.select(appointmentId, options[0].technicianId);
    } catch {
      /* the row keeps working without suggestions */
    }
  }

  select(appointmentId: number, technicianId: number): void {
    this.selectedSignal.update((s) => ({ ...s, [appointmentId]: technicianId }));
  }

  selectedSuggestion(appointmentId: number): TechnicianSuggestion | undefined {
    const id = this.selectedSignal()[appointmentId];
    return this.suggestionsSignal()[appointmentId]?.find((o) => o.technicianId === id);
  }

  async assign(appointmentId: number): Promise<boolean> {
    const technicianId = this.selectedSignal()[appointmentId];
    if (!technicianId) return false;
    this.assigningSignal.set(appointmentId);
    this.errorSignal.set(null);
    try {
      const appointment = await firstValueFrom(this.api.assign(appointmentId, technicianId));
      this.toAssignSignal.update((list) => list.filter((a) => a.id !== appointmentId));
      let message: string | null = null;
      try {
        const sent = await firstValueFrom(this.notificationsApi.ofAppointment(appointmentId));
        message = [...sent].reverse().find((n) => n.kind === 'TECHNICIAN_ASSIGNED')?.body ?? null;
      } catch {
        message = null;
      }
      this.lastAssignmentSignal.set({ appointment, message });
      return true;
    } catch (error) {
      this.errorSignal.set(apiErrorMessage(error, 'No se pudo asignar el técnico.'));
      return false;
    } finally {
      this.assigningSignal.set(null);
    }
  }

  /**
   * Assigns every visible appointment to its selected technician after the contractor approved it.
   * Suggestions are asked again before each one, so the daily limit counts the visits just assigned.
   * Someone at the limit is replaced by the new suggestion; if nobody fits, the appointment stays for manual assignment.
   */
  async assignSuggested(): Promise<void> {
    if (this.bulkRunningSignal()) return;
    this.bulkRunningSignal.set(true);
    this.bulkResultSignal.set(null);
    this.lastAssignmentSignal.set(null);
    let assigned = 0;
    let skipped = 0;
    try {
      for (const a of [...this.visible()]) {
        try {
          const options = await firstValueFrom(this.api.suggestions(a.id));
          this.suggestionsSignal.update((s) => ({ ...s, [a.id]: options }));
          const chosen = options.find((o) => o.technicianId === this.selectedSignal()[a.id] && !o.atCapacity)
            ?? options.find((o) => o.recommended);
          if (!chosen) {
            skipped++;
            continue;
          }
          this.select(a.id, chosen.technicianId);
        } catch {
          skipped++;
          continue;
        }
        if (await this.assign(a.id)) assigned++;
        else skipped++;
      }
    } finally {
      this.lastAssignmentSignal.set(null);
      this.bulkResultSignal.set({ assigned, skipped });
      this.bulkRunningSignal.set(false);
    }
  }

  dismissBulkResult(): void {
    this.bulkResultSignal.set(null);
  }

  dismissLastAssignment(): void {
    this.lastAssignmentSignal.set(null);
  }
}

function normalize(value: string): string {
  return value.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase().trim();
}
