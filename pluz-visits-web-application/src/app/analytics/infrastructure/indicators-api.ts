import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { apiUrl } from '../../shared/infrastructure/api-url';
import { ContractorIndicators } from '../domain/model/contractor-indicators.entity';

@Injectable({ providedIn: 'root' })
export class IndicatorsApi {
  private readonly http = inject(HttpClient);

  contractor(period: 'DAY' | 'WEEK', date?: string): Observable<ContractorIndicators> {
    const params: Record<string, string> = { period };
    if (date) params['date'] = date;
    return this.http.get<ContractorIndicators>(apiUrl('/indicators'), { params });
  }
}
