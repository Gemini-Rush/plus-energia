import { TestBed } from '@angular/core/testing';
import { describe, expect, it } from 'vitest';
import { PresenceGauge } from './presence-gauge';

describe('PresenceGauge', () => {
  it('fills the arc with the value and announces the goal', async () => {
    const fixture = TestBed.createComponent(PresenceGauge);
    fixture.componentRef.setInput('value', 58);
    await fixture.whenStable();
    const svg: SVGElement = fixture.nativeElement.querySelector('svg');
    expect(svg.getAttribute('aria-label')).toBe('Presencia del cliente 58 por ciento, meta 80 por ciento');
    expect(svg.querySelectorAll('path')[1].getAttribute('stroke-dasharray')).toBe('58 100');
  });

  it('says there is no data yet without a value', async () => {
    const fixture = TestBed.createComponent(PresenceGauge);
    await fixture.whenStable();
    expect(fixture.nativeElement.textContent).toContain('—');
  });
});
