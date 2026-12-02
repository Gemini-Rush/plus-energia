import { describe, expect, it } from 'vitest';
import { addDays, initials, shortDate, time12, windowLabel } from './format';

describe('format', () => {
  it('writes times the Peruvian way', () => {
    expect(time12('09:00:00')).toBe('9:00 a. m.');
    expect(time12('12:00')).toBe('12:00 p. m.');
    expect(time12('14:30')).toBe('2:30 p. m.');
    expect(time12('00:15')).toBe('12:15 a. m.');
  });

  it('builds the visit window label', () => {
    expect(windowLabel('09:00:00', '11:00:00')).toBe('9:00 a. m. a 11:00 a. m.');
    expect(windowLabel(null, '11:00')).toBe('');
  });

  it('formats short dates and moves days', () => {
    expect(shortDate('2026-11-25')).toBe('Mié 25 nov');
    expect(addDays('2026-11-30', 1)).toBe('2026-12-01');
  });

  it('takes initials of two words', () => {
    expect(initials('Carlos Ramos Pérez')).toBe('CR');
  });
});
