import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { apiUrl } from '../../shared/infrastructure/api-url';
import { Technician } from '../domain/model/technician.entity';

@Injectable({ providedIn: 'root' })
export class TechniciansApi {
  private readonly http = inject(HttpClient);

  all(): Observable<Technician[]> {
    return this.http.get<Technician[]>(apiUrl('/technicians'));
  }
}
