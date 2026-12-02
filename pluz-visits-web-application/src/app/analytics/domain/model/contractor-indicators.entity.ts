export interface Counts {
  attended: number;
  pending: number;
  rescheduled: number;
  absent: number;
}

export interface Presence {
  value: number | null;
  baseline: number;
  goal: number;
  gapToGoal: number;
  goalReached: boolean;
}

export interface TechnicianPerformance {
  technicianId: number;
  fullName: string;
  initials: string;
  languages: string[];
  zoneLabel: string;
  attended: number;
  pending: number;
  rescheduled: number;
  absent: number;
  presence: number | null;
  visitsToday: number;
}

/** Live indicators of the contractor for a day or a week. */
export interface ContractorIndicators {
  period: 'DAY' | 'WEEK';
  from: string;
  to: string;
  counts: Counts;
  previousCounts: Counts;
  presence: Presence;
  sparklines: { attended: number[]; pending: number[]; rescheduled: number[]; absent: number[] };
  trend: { label: string; weekStart: string; presence: number | null }[];
  funnel: { label: string; value: number; conversion: number | null }[];
  presenceByZone: { zone: string; zoneLabel: string; presence: number | null; performed: number }[];
  languages: { language: string; label: string; customers: number; percent: number }[];
  technicians: TechnicianPerformance[];
  unassignedAppointments: number;
  notContactedCustomers: number;
}
