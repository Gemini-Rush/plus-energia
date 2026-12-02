import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { IamStore } from '../application/iam.store';

export const requireAuthGuard: CanActivateFn = () => {
  const store = inject(IamStore);
  return store.isAuthenticated() ? true : inject(Router).parseUrl('/ingresar');
};

export const guestOnlyGuard: CanActivateFn = () => {
  const store = inject(IamStore);
  return store.isAuthenticated() ? inject(Router).parseUrl('/resumen') : true;
};
