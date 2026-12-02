import { AppointmentStatus } from '../../../shared/domain/model/appointment-status';

export interface RouteStop {
  order: number | null;
  appointmentId: number;
  customerName: string;
  attendeeName: string;
  street: string;
  reference: string | null;
  district: string | null;
  latitude: number;
  longitude: number;
  language: string;
  languageLabel: string;
  windowStart: string;
  windowEnd: string;
  estimatedArrival: string | null;
  status: AppointmentStatus;
  statusLabel: string;
  onTheWay: boolean;
  current: boolean;
  photosSummary: string;
}

/** Ordered route of a technician for one day. */
export interface TechnicianRoute {
  technicianId: number;
  technicianName: string;
  zone: string;
  zoneLabel: string;
  languages: string[];
  date: string;
  started: boolean;
  startedAt: string | null;
  baseLatitude: number;
  baseLongitude: number;
  totalStops: number;
  closedStops: number;
  currentAppointmentId: number | null;
  stops: RouteStop[];
}

export interface RouteChange {
  id: number;
  technicianId: number;
  date: string;
  kind: 'RESCHEDULED' | 'CANCELLED' | 'REASSIGNED' | 'DELAYED';
  message: string;
  createdAt: string;
}
