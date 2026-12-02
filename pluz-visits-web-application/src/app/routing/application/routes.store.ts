import { computed, inject, Injectable, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { CustomerNotification } from '../../communications/domain/model/customer-notification.entity';
import { NotificationsApi } from '../../communications/infrastructure/notifications-api';
import { apiErrorMessage } from '../../shared/infrastructure/api-error';
import { todayIso } from '../../shared/presentation/utils/format';
import { RouteChange, TechnicianRoute } from '../domain/model/technician-route.entity';
import { RoutesApi } from '../infrastructure/routes-api';

/** Routes of the day for the whole contractor, with automatic changes and messages sent to customers. */
@Injectable({ providedIn: 'root' })
export class RoutesStore {
  private readonly api = inject(RoutesApi);
  private readonly notificationsApi = inject(NotificationsApi);

  readonly date = signal(todayIso());
  readonly focusedTechnicianId = signal<number | null>(null);

  private readonly routesSignal = signal<TechnicianRoute[]>([]);
  private readonly changesSignal = signal<RouteChange[]>([]);
  private readonly messagesSignal = signal<CustomerNotification[]>([]);
  private readonly loadingSignal = signal(false);
  private readonly loadedSignal = signal(false);
  private readonly errorSignal = signal<string | null>(null);

  readonly routes = this.routesSignal.asReadonly();
  readonly changes = this.changesSignal.asReadonly();
  readonly messages = this.messagesSignal.asReadonly();
  readonly loading = this.loadingSignal.asReadonly();
  readonly loaded = this.loadedSignal.asReadonly();
  readonly error = this.errorSignal.asReadonly();

  readonly totals = computed(() => {
    const routes = this.routesSignal();
    const stops = routes.flatMap((r) => r.stops);
    return {
      technicians: routes.length,
      stops: stops.length,
      closed: stops.filter((s) => s.status === 'ATENDIDO' || s.status === 'AUSENTE').length,
      started: routes.filter((r) => r.started).length,
    };
  });

  async load(date = this.date()): Promise<void> {
    this.date.set(date);
    this.loadingSignal.set(true);
    try {
      const [routes, changes, messages] = await Promise.all([
        firstValueFrom(this.api.routes(date)),
        firstValueFrom(this.api.changes(date)),
        firstValueFrom(this.notificationsApi.ofDay(date)),
      ]);
      this.routesSignal.set(routes);
      this.changesSignal.set(changes);
      this.messagesSignal.set(messages);
      this.errorSignal.set(null);
      this.loadedSignal.set(true);
    } catch (error) {
      this.errorSignal.set(apiErrorMessage(error, 'No se pudieron cargar las rutas.'));
    } finally {
      this.loadingSignal.set(false);
    }
  }
}
