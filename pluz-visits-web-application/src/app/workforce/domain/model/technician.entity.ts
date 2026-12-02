export interface Technician {
  id: number;
  fullName: string;
  initials: string;
  zone: string;
  zoneLabel: string;
  languages: { code: string; label: string }[];
  contractorId: number;
  contractorName: string;
  baseLatitude: number;
  baseLongitude: number;
  phone: string | null;
}
