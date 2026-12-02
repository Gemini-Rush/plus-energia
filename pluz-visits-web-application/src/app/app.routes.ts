import { Routes } from '@angular/router';
import { guestOnlyGuard, requireAuthGuard } from './iam/infrastructure/auth.guards';
import { Layout } from './shared/presentation/components/layout/layout';

const title = (page: string) => `${page} | Pluz Energía`;

export const routes: Routes = [
  {
    path: 'ingresar',
    canActivate: [guestOnlyGuard],
    title: title('Ingresar'),
    loadComponent: () => import('./iam/presentation/views/sign-in/sign-in').then((m) => m.SignIn),
  },
  {
    path: '',
    component: Layout,
    canActivate: [requireAuthGuard],
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'resumen' },
      {
        path: 'resumen',
        title: title('Resumen'),
        loadComponent: () => import('./analytics/presentation/views/summary/summary').then((m) => m.Summary),
      },
      {
        path: 'citas',
        title: title('Citas por asignar'),
        loadComponent: () => import('./scheduling/presentation/views/appointments/appointments').then((m) => m.Appointments),
      },
      {
        path: 'rutas',
        title: title('Rutas del día'),
        loadComponent: () => import('./routing/presentation/views/routes/routes').then((m) => m.Routes),
      },
      {
        path: 'tecnicos',
        title: title('Técnicos'),
        loadComponent: () => import('./workforce/presentation/views/technicians/technicians').then((m) => m.Technicians),
      },
    ],
  },
  { path: '**', redirectTo: '' },
];
