import { Component, computed, inject } from '@angular/core';
import { RoutesStore } from '../../../application/routes.store';
import { RouteStop, TechnicianRoute } from '../../../domain/model/technician-route.entity';
import { RouteMap } from '../../components/route-map/route-map';
import { StatusChip } from '../../../../shared/presentation/components/status-chip/status-chip';
import { EmptyState } from '../../../../shared/presentation/components/empty-state/empty-state';
import { MessagesFeed } from '../../../../communications/presentation/components/messages-feed/messages-feed';
import { ROUTE_COLORS } from '../../../../shared/domain/model/zone';
import { isClosedStatus } from '../../../../shared/domain/model/appointment-status';
import { addDays, instantTime, longDate, time12, todayIso, windowLabel } from '../../../../shared/presentation/utils/format';
import { poll } from '../../../../shared/presentation/utils/polling';

@Component({
  selector: 'app-routes',
  imports: [RouteMap, StatusChip, EmptyState, MessagesFeed],
  templateUrl: './routes.html',
  styleUrl: './routes.css',
})
export class Routes {
  protected readonly store = inject(RoutesStore);
  protected readonly time12 = time12;
  protected readonly windowLabel = windowLabel;
  protected readonly instantTime = instantTime;
  protected readonly isClosed = isClosedStatus;

  protected readonly colors = computed<Record<number, string>>(() =>
    Object.fromEntries(this.store.routes().map((r, i) => [r.technicianId, ROUTE_COLORS[i % ROUTE_COLORS.length]])));

  protected readonly dateTitle = computed(() => {
    const d = this.store.date();
    const today = todayIso();
    const label = longDate(d);
    if (d === today) return `Hoy, ${label}`;
    if (d === addDays(today, 1)) return `Mañana, ${label}`;
    if (d === addDays(today, -1)) return `Ayer, ${label}`;
    return label.charAt(0).toUpperCase() + label.slice(1);
  });

  protected readonly isToday = computed(() => this.store.date() === todayIso());

  constructor() {
    poll(() => void this.store.load());
  }

  protected shift(days: number): void {
    this.store.focusedTechnicianId.set(null);
    void this.store.load(addDays(this.store.date(), days));
  }

  protected goToday(): void {
    void this.store.load(todayIso());
  }

  protected focus(route: TechnicianRoute): void {
    this.store.focusedTechnicianId.set(this.store.focusedTechnicianId() === route.technicianId ? null : route.technicianId);
  }

  protected progress(route: TechnicianRoute): number {
    return route.totalStops ? Math.round((route.closedStops * 100) / route.totalStops) : 0;
  }

  protected routeState(route: TechnicianRoute): string {
    if (route.totalStops > 0 && route.closedStops === route.totalStops) return 'Ruta terminada';
    if (route.started) return `En ruta desde las ${instantTime(route.startedAt)}`;
    return 'Sin iniciar';
  }

  protected stopTime(stop: RouteStop): string {
    const window = windowLabel(stop.windowStart, stop.windowEnd);
    return stop.estimatedArrival && !isClosedStatus(stop.status) ? `${window}, llegada ${time12(stop.estimatedArrival)}` : window;
  }

  protected scrollToStop(appointmentId: number): void {
    document.getElementById(`stop-${appointmentId}`)?.scrollIntoView({ behavior: 'smooth', block: 'center' });
  }
}
