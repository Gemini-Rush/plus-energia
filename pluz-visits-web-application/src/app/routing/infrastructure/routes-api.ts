import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { apiUrl } from '../../shared/infrastructure/api-url';
import { RouteChange, TechnicianRoute } from '../domain/model/technician-route.entity';

@Injectable({ providedIn: 'root' })
export class RoutesApi {
  private readonly http = inject(HttpClient);

  routes(date: string): Observable<TechnicianRoute[]> {
    return this.http.get<TechnicianRoute[]>(apiUrl('/routes'), { params: { date } });
  }

  technicianRoute(technicianId: number, date: string): Observable<TechnicianRoute> {
    return this.http.get<TechnicianRoute>(apiUrl(`/routes/technicians/${technicianId}`), { params: { date } });
  }

  changes(date: string): Observable<RouteChange[]> {
    return this.http.get<RouteChange[]>(apiUrl('/route-changes'), { params: { date } });
  }
}
