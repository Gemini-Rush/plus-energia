import { inject, Injectable, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { apiErrorMessage } from '../../shared/infrastructure/api-error';
import { ContractorIndicators } from '../domain/model/contractor-indicators.entity';
import { IndicatorsApi } from '../infrastructure/indicators-api';

@Injectable({ providedIn: 'root' })
export class IndicatorsStore {
  private readonly api = inject(IndicatorsApi);

  readonly period = signal<'DAY' | 'WEEK'>('DAY');
  private readonly dataSignal = signal<ContractorIndicators | null>(null);
  private readonly errorSignal = signal<string | null>(null);
  private readonly loadingSignal = signal(false);

  readonly data = this.dataSignal.asReadonly();
  readonly error = this.errorSignal.asReadonly();
  readonly loading = this.loadingSignal.asReadonly();

  async load(period = this.period()): Promise<void> {
    this.period.set(period);
    this.loadingSignal.set(true);
    try {
      this.dataSignal.set(await firstValueFrom(this.api.contractor(period)));
      this.errorSignal.set(null);
    } catch (error) {
      this.errorSignal.set(apiErrorMessage(error, 'No se pudieron cargar los indicadores.'));
    } finally {
      this.loadingSignal.set(false);
    }
  }
}
