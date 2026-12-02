import { Component, inject } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { IamStore } from '../../../../iam/application/iam.store';
import { AppointmentsStore } from '../../../../scheduling/application/appointments.store';
import { initials } from '../../utils/format';
import { poll } from '../../utils/polling';

interface NavItem {
  path: string;
  label: string;
  icon: string;
  badge?: boolean;
}

@Component({
  selector: 'app-layout',
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  templateUrl: './layout.html',
  styleUrl: './layout.css',
})
export class Layout {
  protected readonly iam = inject(IamStore);
  protected readonly appointments = inject(AppointmentsStore);
  protected readonly initials = initials;

  protected readonly nav: NavItem[] = [
    { path: '/resumen', label: 'Resumen', icon: 'M4 20V10M10 20V4M16 20v-7M22 20H2' },
    { path: '/citas', label: 'Citas por asignar', icon: 'M3 6h18v15H3zM3 10h18M8 3v4M16 3v4M8 15l2.5 2.5L16 13', badge: true },
    { path: '/rutas', label: 'Rutas del día', icon: 'M6 19a2 2 0 1 0 0-4 2 2 0 0 0 0 4zM18 9a2 2 0 1 0 0-4 2 2 0 0 0 0 4zM8 17h6a3 3 0 0 0 0-6h-4a3 3 0 0 1 0-6h6' },
    { path: '/tecnicos', label: 'Técnicos', icon: 'M9 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8zM2 21c0-4 3-6 7-6s7 2 7 6M17 4a4 4 0 0 1 0 7M19 15c2 1 3 3 3 6' },
  ];

  constructor() {
    poll(() => void this.appointments.load());
  }
}
