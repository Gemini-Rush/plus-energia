import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { beforeEach, describe, expect, it } from 'vitest';
import { AppointmentsStore } from './appointments.store';
import { Appointment } from '../domain/model/appointment.entity';

function appointment(id: number, name: string, zone: 'PANAMERICANA' | 'COLONIAL', language: 'ESPANOL' | 'QUECHUA'): Appointment {
  return {
    id, requestNumber: `FAC-${id}`, status: 'CONFIRMADO', statusLabel: 'Confirmado',
    customer: { fullName: name, attendeeName: name, maskedPhone: '*** *** 321', language, languageLabel: language },
    address: { street: 'Av. Los Pinos 214', reference: null, district: null, zone, zoneLabel: zone, latitude: -12, longitude: -77 },
    visitDate: '2026-11-25', windowStart: '09:00:00', windowEnd: '11:00:00', technicianId: null, technicianName: null,
    routeOrder: null, estimatedArrival: null, onTheWayAt: null, rescheduleCount: 0, offeredDates: null, photos: [],
    photosSummary: 'Fotos pendientes', canReschedule: true, chatOpen: false,
  };
}

const suggestion = { technicianId: 7, fullName: 'Carlos Ramos', initials: 'CR', zone: 'PANAMERICANA', zoneLabel: 'Panamericana',
  languages: ['Español', 'Quechua'], visitsThatDay: 5, speaksCustomerLanguage: true, sameZone: true, recommended: true,
  distanceKm: 3.2, atCapacity: false };

describe('AppointmentsStore', () => {
  let store: AppointmentsStore;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    store = TestBed.inject(AppointmentsStore);
    http = TestBed.inject(HttpTestingController);
  });

  async function load(list: Appointment[]) {
    const done = store.load();
    http.expectOne((r) => r.url === '/api/v1/appointments' && r.params.get('assigned') === 'false').flush(list);
    http.expectOne((r) => r.url === '/api/v1/appointments' && r.params.get('status') === 'NO_CONTACTADO').flush([]);
    await done;
    list.forEach((a) => http.expectOne(`/api/v1/appointments/${a.id}/technician-suggestions`).flush([suggestion]));
    await Promise.resolve();
  }

  it('loads unassigned appointments and preselects the suggested technician', async () => {
    await load([appointment(1, 'María Quispe', 'PANAMERICANA', 'ESPANOL')]);
    expect(store.unassignedCount()).toBe(1);
    expect(store.selected()[1]).toBe(7);
    expect(store.selectedSuggestion(1)?.fullName).toBe('Carlos Ramos');
  });

  it('filters by zone, language and search ignoring accents', async () => {
    await load([appointment(1, 'María Quispe', 'PANAMERICANA', 'ESPANOL'), appointment(2, 'Julia Condori', 'COLONIAL', 'QUECHUA')]);
    store.zone.set('COLONIAL');
    expect(store.visible().map((a) => a.id)).toEqual([2]);
    store.zone.set(null);
    store.language.set('ESPANOL');
    expect(store.visible().map((a) => a.id)).toEqual([1]);
    store.language.set(null);
    store.search.set('maria');
    expect(store.visible().map((a) => a.id)).toEqual([1]);
  });

  it('assigns, removes the row and shows the WhatsApp the customer received', async () => {
    await load([appointment(1, 'María Quispe', 'PANAMERICANA', 'ESPANOL')]);
    const done = store.assign(1);
    const req = http.expectOne('/api/v1/appointments/1/technician');
    expect(req.request.method).toBe('PATCH');
    expect(req.request.body).toEqual({ technicianId: 7 });
    req.flush({ ...appointment(1, 'María Quispe', 'PANAMERICANA', 'ESPANOL'), technicianId: 7, technicianName: 'Carlos Ramos' });
    await Promise.resolve();
    await Promise.resolve();
    http.expectOne('/api/v1/appointments/1/notifications').flush([
      { id: 1, appointmentId: 1, recipientName: 'María Quispe', kind: 'TECHNICIAN_ASSIGNED', kindLabel: 'Técnico asignado',
        body: 'Tu visita fue asignada. Te atenderá Carlos Ramos.', sentAt: '2026-11-25T14:00:00Z' },
    ]);
    expect(await done).toBe(true);
    expect(store.unassignedCount()).toBe(0);
    expect(store.lastAssignment()?.message).toContain('Carlos Ramos');
  });

  it('keeps the row and shows the reason when the API rejects the assignment', async () => {
    await load([appointment(1, 'María Quispe', 'PANAMERICANA', 'ESPANOL')]);
    const done = store.assign(1);
    http.expectOne('/api/v1/appointments/1/technician')
      .flush({ message: 'El técnico ya va en camino, no se puede reasignar' }, { status: 409, statusText: 'Conflict' });
    expect(await done).toBe(false);
    expect(store.unassignedCount()).toBe(1);
    expect(store.error()).toContain('ya va en camino');
  });

  it('assigns every visible appointment after approval, asking the suggestions again before each one', async () => {
    await load([appointment(1, 'María Quispe', 'PANAMERICANA', 'ESPANOL'), appointment(2, 'Rosa Huamán', 'PANAMERICANA', 'ESPANOL')]);
    const done = store.assignSuggested();
    const settle = async () => { for (let i = 0; i < 6; i++) await Promise.resolve(); };
    for (const id of [1, 2]) {
      await settle();
      http.expectOne(`/api/v1/appointments/${id}/technician-suggestions`).flush([suggestion]);
      await settle();
      http.expectOne(`/api/v1/appointments/${id}/technician`)
        .flush({ ...appointment(id, 'Cliente', 'PANAMERICANA', 'ESPANOL'), technicianId: 7, technicianName: 'Carlos Ramos' });
      await settle();
      http.expectOne(`/api/v1/appointments/${id}/notifications`).flush([]);
    }
    await done;
    expect(store.bulkResult()).toEqual({ assigned: 2, skipped: 0 });
    expect(store.unassignedCount()).toBe(0);
  });

  it('leaves for manual assignment the appointment nobody can take', async () => {
    await load([appointment(1, 'María Quispe', 'PANAMERICANA', 'ESPANOL')]);
    const done = store.assignSuggested();
    for (let i = 0; i < 6; i++) await Promise.resolve();
    http.expectOne('/api/v1/appointments/1/technician-suggestions').flush([{ ...suggestion, recommended: false, atCapacity: true }]);
    await done;
    expect(store.bulkResult()).toEqual({ assigned: 0, skipped: 1 });
    expect(store.unassignedCount()).toBe(1);
  });
});
