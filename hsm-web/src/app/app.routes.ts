import { Routes } from '@angular/router';
import { authGuard, roleGuard } from './core/auth';

export const routes: Routes = [
  { path: 'login', loadComponent: () => import('./pages/login').then(m => m.LoginPage) },
  {
    path: '',
    canActivate: [authGuard],
    loadComponent: () => import('./layout/shell').then(m => m.Shell),
    children: [
      { path: '', pathMatch: 'full', loadComponent: () => import('./pages/security-module').then(m => m.SecurityModulePage) },
      {
        path: 'keys',
        canActivate: [roleGuard('ADMINISTRATOR', 'KEY_MANAGER', 'CRYPTO_OPERATOR', 'AUDITOR')],
        loadComponent: () => import('./pages/keys').then(m => m.KeysPage),
      },
      {
        path: 'crypto',
        canActivate: [roleGuard('CRYPTO_OPERATOR')],
        loadComponent: () => import('./pages/crypto').then(m => m.CryptoPage),
      },
      {
        path: 'audit',
        canActivate: [roleGuard('AUDITOR')],
        loadComponent: () => import('./pages/audit').then(m => m.AuditPage),
      },
      {
        path: 'users',
        canActivate: [roleGuard('ADMINISTRATOR')],
        loadComponent: () => import('./pages/users').then(m => m.UsersPage),
      },
      { path: 'account', loadComponent: () => import('./pages/account').then(m => m.AccountPage) },
    ],
  },
  { path: '**', redirectTo: '' },
];
