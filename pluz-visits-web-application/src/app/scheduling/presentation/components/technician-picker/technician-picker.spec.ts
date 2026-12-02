import { TestBed } from '@angular/core/testing';
import { describe, expect, it } from 'vitest';
import { TechnicianPicker } from './technician-picker';

const options = [
  { technicianId: 1, fullName: 'Carlos Ramos', initials: 'CR', zone: 'PANAMERICANA', zoneLabel: 'Panamericana',
    languages: ['Español', 'Quechua'], visitsThatDay: 5, speaksCustomerLanguage: true, sameZone: true, recommended: true },
  { technicianId: 2, fullName: 'Diego Salas', initials: 'DS', zone: 'COLONIAL', zoneLabel: 'Colonial',
    languages: ['Español'], visitsThatDay: 1, speaksCustomerLanguage: false, sameZone: false, recommended: false },
];

describe('TechnicianPicker', () => {
  it('shows the selection, explains each option and emits the choice', async () => {
    const fixture = TestBed.createComponent(TechnicianPicker);
    fixture.componentRef.setInput('options', options);
    fixture.componentRef.setInput('selectedId', 1);
    fixture.componentRef.setInput('customerLanguage', 'Quechua');
    let picked: number | undefined;
    fixture.componentInstance.picked.subscribe((id) => (picked = id));
    await fixture.whenStable();

    const el: HTMLElement = fixture.nativeElement;
    expect(el.querySelector('.trigger')!.textContent).toContain('Carlos Ramos');
    expect(el.querySelector('.trigger')!.textContent).toContain('Sugerido');

    (el.querySelector('.trigger') as HTMLButtonElement).click();
    await fixture.whenStable();
    const rows = el.querySelectorAll('[role="option"]');
    expect(rows.length).toBe(2);
    expect(rows[0].textContent).toContain('Habla quechua');
    expect(rows[1].textContent).toContain('No habla quechua');

    (rows[1] as HTMLButtonElement).click();
    await fixture.whenStable();
    expect(picked).toBe(2);
    expect(el.querySelector('[role="listbox"]')).toBeNull();
  });
});
