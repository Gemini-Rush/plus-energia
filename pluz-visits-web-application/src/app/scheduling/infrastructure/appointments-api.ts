import { HttpClient, HttpParams } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { apiUrl } from '../../shared/infrastructure/api-url';
import { Appointment } from '../domain/model/appointment.entity';
import { TechnicianSuggestion } from '../domain/model/technician-suggestion.entity';

export interface AppointmentFilters {
  from?: string;
  to?: string;
  status?: string[];
  zone?: string | null;
  language?: string | null;
  assigned?: boolean;
  technicianId?: number;
}

@Injectable({ providedIn: 'root' })
export class AppointmentsApi {
  private readonly http = inject(HttpClient);

  search(filters: AppointmentFilters): Observable<Appointment[]> {
    let params = new HttpParams();
    if (filters.from) params = params.set('from', filters.from);
    if (filters.to) params = params.set('to', filters.to);
    if (filters.status?.length) params = params.set('status', filters.status.join(','));
    if (filters.zone) params = params.set('zone', filters.zone);
    if (filters.language) params = params.set('language', filters.language);
    if (filters.assigned !== undefined) params = params.set('assigned', String(filters.assigned));
    if (filters.technicianId) params = params.set('technicianId', String(filters.technicianId));
    return this.http.get<Appointment[]>(apiUrl('/appointments'), { params });
  }

  suggestions(appointmentId: number): Observable<TechnicianSuggestion[]> {
    return this.http.get<TechnicianSuggestion[]>(apiUrl(`/appointments/${appointmentId}/technician-suggestions`));
  }

  assign(appointmentId: number, technicianId: number): Observable<Appointment> {
    return this.http.patch<Appointment>(apiUrl(`/appointments/${appointmentId}/technician`), { technicianId });
  }
}
