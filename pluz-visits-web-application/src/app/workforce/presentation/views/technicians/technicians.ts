import { Component, computed, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { TechniciansApi } from '../../../infrastructure/technicians-api';
import { Technician } from '../../../domain/model/technician.entity';
import { IndicatorsApi } from '../../../../analytics/infrastructure/indicators-api';
import { TechnicianPerformance } from '../../../../analytics/domain/model/contractor-indicators.entity';
import { RoutesApi } from '../../../../routing/infrastructure/routes-api';
import { TechnicianRoute } from '../../../../routing/domain/model/technician-route.entity';
import { RouteMap } from '../../../../routing/presentation/components/route-map/route-map';
import { StatusChip } from '../../../../shared/presentation/components/status-chip/status-chip';
import { EmptyState } from '../../../../shared/presentation/components/empty-state/empty-state';
import { apiErrorMessage } from '../../../../shared/infrastructure/api-error';
import { zoneColor } from '../../../../shared/domain/model/zone';
import { time12, todayIso, windowLabel } from '../../../../shared/presentation/utils/format';

@Component({
  selector: 'app-technicians',
  imports: [RouteMap, StatusChip, EmptyState],
  templateUrl: './technicians.html',
  styleUrl: './technicians.css',
})
export class Technicians {
  private readonly techniciansApi = inject(TechniciansApi);
  private readonly indicatorsApi = inject(IndicatorsApi);
  private readonly routesApi = inject(RoutesApi);

  protected readonly zoneColor = zoneColor;
  protected readonly windowLabel = windowLabel;
  protected readonly time12 = time12;

  protected readonly technicians = signal<Technician[]>([]);
  protected readonly performance = signal<Record<number, TechnicianPerformance>>({});
  protected readonly selectedId = signal<number | null>(null);
  protected readonly route = signal<TechnicianRoute | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly loaded = signal(false);

  protected readonly selected = computed(() => this.technicians().find((t) => t.id === this.selectedId()) ?? null);
  protected readonly routeColors = computed<Record<number, string>>(() => {
    const t = this.selected();
    return t ? { [t.id]: zoneColor(t.zone) } : {};
  });

  constructor() {
    void this.load();
  }

  private async load(): Promise<void> {
    try {
      const [technicians, indicators] = await Promise.all([
        firstValueFrom(this.techniciansApi.all()),
        firstValueFrom(this.indicatorsApi.contractor('WEEK')),
      ]);
      this.technicians.set(technicians);
      this.performance.set(Object.fromEntries(indicators.technicians.map((t) => [t.technicianId, t])));
      this.loaded.set(true);
      if (technicians.length) await this.select(technicians[0]);
    } catch (error) {
      this.error.set(apiErrorMessage(error, 'No se pudieron cargar los técnicos.'));
    }
  }

  protected async select(technician: Technician): Promise<void> {
    this.selectedId.set(technician.id);
    this.route.set(null);
    try {
      this.route.set(await firstValueFrom(this.routesApi.technicianRoute(technician.id, todayIso())));
    } catch (error) {
      this.error.set(apiErrorMessage(error, 'No se pudo cargar la ruta.'));
    }
  }
}
