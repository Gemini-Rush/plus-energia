import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { apiUrl } from '../../shared/infrastructure/api-url';
import { CustomerNotification } from '../domain/model/customer-notification.entity';

@Injectable({ providedIn: 'root' })
export class NotificationsApi {
  private readonly http = inject(HttpClient);

  ofDay(date: string): Observable<CustomerNotification[]> {
    return this.http.get<CustomerNotification[]>(apiUrl('/notifications'), { params: { date } });
  }

  ofAppointment(appointmentId: number): Observable<CustomerNotification[]> {
    return this.http.get<CustomerNotification[]>(apiUrl(`/appointments/${appointmentId}/notifications`));
  }
}
