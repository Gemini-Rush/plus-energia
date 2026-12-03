/** Technician ranked for an appointment: language first, then distance to the customer, then zone and load. */
export interface TechnicianSuggestion {
  technicianId: number;
  fullName: string;
  initials: string;
  zone: string;
  zoneLabel: string;
  languages: string[];
  visitsThatDay: number;
  speaksCustomerLanguage: boolean;
  sameZone: boolean;
  recommended: boolean;
  /** Km from the technician's base to the customer; null when unknown. */
  distanceKm: number | null;
  /** The technician already has the daily maximum of visits. */
  atCapacity: boolean;
}
