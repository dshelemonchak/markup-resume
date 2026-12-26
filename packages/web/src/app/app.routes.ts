import type { Routes } from '@angular/router';
import { signedInGuard } from './api/signed-in-guard';
import type { Section } from './pages/in-development-section';

/** A screen that is not built yet, shown by the stand-in page for its section. */
const inDevelopment = (path: string, section: Section) => ({
  path,
  loadComponent: () => import('./pages/in-development/in-development').then((m) => m.InDevelopment),
  data: { section },
});

export const routes: Routes = [
  {
    path: '',
    pathMatch: 'full',
    loadComponent: () => import('./pages/landing/landing').then((m) => m.Landing),
  },
  {
    path: '',
    canActivate: [signedInGuard],
    loadComponent: () => import('./layout/shell/shell').then((m) => m.Shell),
    children: [
      {
        path: 'cvs',
        loadComponent: () => import('./pages/workspace/workspace').then((m) => m.Workspace),
      },
      {
        path: 'applications',
        loadComponent: () => import('./pages/applications/applications').then((m) => m.Applications),
      },
      inDevelopment('master-file', 'masterFile'),
      {
        path: 'templates',
        loadComponent: () => import('./pages/templates/templates').then((m) => m.Templates),
      },
      {
        path: 'account',
        loadComponent: () => import('./pages/account/account').then((m) => m.Account),
      },
      {
        path: 'dev-playground',
        loadComponent: () => import('./pages/playground/playground').then((m) => m.Playground),
      },
    ],
  },
];
