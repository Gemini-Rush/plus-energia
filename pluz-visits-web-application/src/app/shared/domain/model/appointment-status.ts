/** Estados de la cita de factibilidad, iguales a los del backend. */
export type AppointmentStatus =
  | 'PENDIENTE'
  | 'CONFIRMADO'
  | 'REPROGRAMADO'
  | 'NO_CONTACTADO'
  | 'CANCELADO'
  | 'ATENDIENDO'
  | 'ATENDIDO'
  | 'AUSENTE';

export const STATUS_LABELS: Record<AppointmentStatus, string> = {
  PENDIENTE: 'Pendiente',
  CONFIRMADO: 'Confirmado',
  REPROGRAMADO: 'Reprogramado',
  NO_CONTACTADO: 'No contactado',
  CANCELADO: 'Cancelado',
  ATENDIENDO: 'Atendiendo',
  ATENDIDO: 'Atendido',
  AUSENTE: 'Cliente ausente',
};

/** CSS custom properties (foreground, background) for each status. */
export function statusColors(status: string): { fg: string; bg: string } {
  const key = status.toLowerCase().replace('_', '');
  return { fg: `var(--st-${key})`, bg: `var(--st-${key}-bg)` };
}

export function isClosedStatus(status: string): boolean {
  return status === 'ATENDIDO' || status === 'AUSENTE' || status === 'CANCELADO';
}
