export type ZoneCode = 'PANAMERICANA' | 'COLONIAL' | 'NORTE_CHICO';
export type LanguageCode = 'ESPANOL' | 'QUECHUA' | 'INGLES';

export const ZONES: { code: ZoneCode; label: string; color: string }[] = [
  { code: 'PANAMERICANA', label: 'Panamericana', color: '#1b4db1' },
  { code: 'COLONIAL', label: 'Colonial', color: '#0e7c86' },
  { code: 'NORTE_CHICO', label: 'Norte Chico', color: '#6d4ac2' },
];

export const LANGUAGES: { code: LanguageCode; label: string }[] = [
  { code: 'ESPANOL', label: 'Español' },
  { code: 'QUECHUA', label: 'Quechua' },
  { code: 'INGLES', label: 'Inglés' },
];

export function zoneColor(code: string): string {
  return ZONES.find((z) => z.code === code)?.color ?? '#4c5670';
}

/** Distinct colors for technician routes on the map. */
export const ROUTE_COLORS = ['#1b4db1', '#0e7c86', '#6d4ac2', '#c2410c', '#1e7b3f', '#b42318', '#8a5a00', '#3b6fd8'];
