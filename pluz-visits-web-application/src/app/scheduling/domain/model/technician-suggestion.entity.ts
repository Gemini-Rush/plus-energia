/** Technician ranked for an appointment: language first, then zone, then load. */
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
}
