import { AppointmentStatus } from '../../../shared/domain/model/appointment-status';
import { LanguageCode, ZoneCode } from '../../../shared/domain/model/zone';

export interface PhotoEvidence {
  type: 'FACHADA' | 'MEDIDOR';
  typeLabel: string;
  reviewStatus: string;
  reviewStatusLabel: string;
  url: string | null;
  note: string | null;
}

/** Feasibility visit appointment as seen by the contractor. */
export interface Appointment {
  id: number;
  requestNumber: string;
  status: AppointmentStatus;
  statusLabel: string;
  customer: { fullName: string; attendeeName: string; maskedPhone: string; language: LanguageCode; languageLabel: string };
  address: {
    street: string;
    reference: string | null;
    district: string | null;
    zone: ZoneCode;
    zoneLabel: string;
    latitude: number;
    longitude: number;
  };
  visitDate: string | null;
  windowStart: string | null;
  windowEnd: string | null;
  technicianId: number | null;
  technicianName: string | null;
  routeOrder: number | null;
  estimatedArrival: string | null;
  onTheWayAt: string | null;
  rescheduleCount: number;
  offeredDates: string | null;
  photos: PhotoEvidence[];
  photosSummary: string;
  canReschedule: boolean;
  chatOpen: boolean;
}
