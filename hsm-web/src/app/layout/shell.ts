import { Component, computed, inject } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatListModule } from '@angular/material/list';
import { MatSidenavModule } from '@angular/material/sidenav';
import { MatToolbarModule } from '@angular/material/toolbar';
import { MatTooltipModule } from '@angular/material/tooltip';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { Auth } from '../core/auth';
import { Role } from '../core/models';

interface NavItem {
  path: string;
  label: string;
  icon: string;
  roles: Role[];
}

const NAV: NavItem[] = [
  { path: '/', label: 'Módulo de seguridad', icon: 'shield_lock', roles: [] },
  { path: '/keys', label: 'Claves', icon: 'key', roles: ['ADMINISTRATOR', 'KEY_MANAGER', 'CRYPTO_OPERATOR', 'AUDITOR'] },
  { path: '/crypto', label: 'Operaciones', icon: 'enhanced_encryption', roles: ['CRYPTO_OPERATOR'] },
  { path: '/audit', label: 'Auditoría', icon: 'policy', roles: ['AUDITOR'] },
  { path: '/users', label: 'Usuarios', icon: 'group', roles: ['ADMINISTRATOR'] },
];

@Component({
  selector: 'hsm-shell',
  imports: [
    RouterOutlet, RouterLink, RouterLinkActive, MatSidenavModule, MatToolbarModule, MatListModule,
    MatIconModule, MatButtonModule, MatTooltipModule,
  ],
  template: `
    <mat-sidenav-container class="shell">
      <mat-sidenav mode="side" opened class="nav">
        <div class="brand">
          <mat-icon>memory</mat-icon>
          <span>iCesofT HSM</span>
        </div>
        <mat-nav-list>
          @for (item of navigation(); track item.path) {
            <a mat-list-item [routerLink]="item.path" routerLinkActive="active"
               [routerLinkActiveOptions]="{ exact: item.path === '/' }">
              <mat-icon matListItemIcon>{{ item.icon }}</mat-icon>
              <span matListItemTitle>{{ item.label }}</span>
            </a>
          }
        </mat-nav-list>
      </mat-sidenav>
      <mat-sidenav-content>
        <mat-toolbar class="toolbar">
          <span class="spacer"></span>
          <a mat-button routerLink="/account" matTooltip="Mi cuenta">
            <mat-icon>account_circle</mat-icon>
            {{ auth.user()?.username }}
          </a>
          <button mat-icon-button (click)="auth.logout()" matTooltip="Cerrar sesión" aria-label="Cerrar sesión">
            <mat-icon>logout</mat-icon>
          </button>
        </mat-toolbar>
        <main class="content">
          <router-outlet />
        </main>
      </mat-sidenav-content>
    </mat-sidenav-container>
  `,
  styles: `
    .shell { height: 100vh; }
    .nav { width: 248px; border-right: 1px solid var(--mat-sys-outline-variant); }
    .brand { display: flex; align-items: center; gap: 12px; padding: 20px 16px; font: var(--mat-sys-title-medium); }
    .brand mat-icon { color: var(--mat-sys-primary); }
    .active { background: var(--mat-sys-secondary-container); }
    .toolbar { background: transparent; border-bottom: 1px solid var(--mat-sys-outline-variant); }
    .spacer { flex: 1; }
    .content { padding: 24px; max-width: 1280px; }
  `,
})
export class Shell {
  protected readonly auth = inject(Auth);
  protected readonly navigation = computed(() => {
    this.auth.user();
    return NAV.filter(item => item.roles.length === 0 || this.auth.hasAnyRole(...item.roles));
  });
}
