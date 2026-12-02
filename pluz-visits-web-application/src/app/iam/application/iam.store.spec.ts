import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter, Router } from '@angular/router';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { IamStore } from './iam.store';

describe('IamStore', () => {
  let store: IamStore;
  let http: HttpTestingController;

  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])] });
    store = TestBed.inject(IamStore);
    http = TestBed.inject(HttpTestingController);
    vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
  });

  it('signs in a coordinator and keeps the session', async () => {
    const result = store.signIn({ username: 'marco.lara', password: 'x' });
    http.expectOne('/api/v1/authentication/sign-in')
      .flush({ id: 1, username: 'marco.lara', fullName: 'Marco Lara', role: 'CONTRACTOR', token: 'jwt' });
    expect(await result).toBe(true);
    expect(store.isAuthenticated()).toBe(true);
    expect(JSON.parse(localStorage.getItem('pluz.session')!).token).toBe('jwt');
  });

  it('rejects technicians: they use the mobile app', async () => {
    const result = store.signIn({ username: 'carlos.ramos', password: 'x' });
    http.expectOne('/api/v1/authentication/sign-in')
      .flush({ id: 2, username: 'carlos.ramos', fullName: 'Carlos Ramos', role: 'TECHNICIAN', token: 'jwt' });
    expect(await result).toBe(false);
    expect(store.isAuthenticated()).toBe(false);
    expect(store.error()).toContain('app móvil');
  });

  it('shows the API message on wrong password', async () => {
    const result = store.signIn({ username: 'marco.lara', password: 'mala' });
    http.expectOne('/api/v1/authentication/sign-in')
      .flush({ message: 'Usuario o contraseña incorrectos' }, { status: 401, statusText: 'Unauthorized' });
    expect(await result).toBe(false);
    expect(store.error()).toBe('Usuario o contraseña incorrectos');
  });
});
