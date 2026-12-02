import { HttpErrorResponse } from '@angular/common/http';

/** Turns an API error into a sentence the coordinator can act on. */
export function apiErrorMessage(error: unknown, fallback = 'No se pudo completar la acción.'): string {
  if (error instanceof HttpErrorResponse) {
    if (error.status === 0) return 'No hay conexión con el servidor. Revisa que la API esté encendida.';
    const message = (error.error as { message?: string } | null)?.message;
    if (message) return message;
    if (error.status === 401) return 'Tu sesión venció. Vuelve a iniciar sesión.';
    if (error.status === 403) return 'No tienes permiso para esta acción.';
  }
  return fallback;
}
