import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, throwError } from 'rxjs';
import { IamStore } from '../application/iam.store';

/** Adds the bearer token and signs out when the API answers 401. */
export const iamInterceptor: HttpInterceptorFn = (req, next) => {
  const store = inject(IamStore);
  const token = store.currentUser()?.token;
  const request = token ? req.clone({ setHeaders: { Authorization: `Bearer ${token}` } }) : req;
  return next(request).pipe(
    catchError((error: unknown) => {
      if (error instanceof HttpErrorResponse && error.status === 401 && token) store.signOut();
      return throwError(() => error);
    }),
  );
};
