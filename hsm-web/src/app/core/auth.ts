import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { catchError, tap, throwError } from 'rxjs';
import { Api } from './api';
import { Role, TokenResponse } from './models';

const STORAGE_KEY = 'icesoft-hsm.session';

@Injectable({ providedIn: 'root' })
export class Auth {
  private readonly api = inject(Api);
  private readonly router = inject(Router);
  private readonly session = signal<TokenResponse | null>(Auth.restore());

  readonly user = computed(() => this.session());
  readonly authenticated = computed(() => this.session() !== null);

  login(username: string, password: string) {
    return this.api.token(username, password).pipe(tap(session => {
      sessionStorage.setItem(STORAGE_KEY, JSON.stringify(session));
      this.session.set(session);
    }));
  }

  logout() {
    sessionStorage.removeItem(STORAGE_KEY);
    this.session.set(null);
    this.router.navigateByUrl('/login');
  }

  token(): string | null {
    return this.session()?.accessToken ?? null;
  }

  hasAnyRole(...roles: Role[]): boolean {
    const granted = this.session()?.roles ?? [];
    return roles.some(role => granted.includes(role));
  }

  private static restore(): TokenResponse | null {
    const raw = sessionStorage.getItem(STORAGE_KEY);
    if (!raw) {
      return null;
    }
    const session = JSON.parse(raw) as TokenResponse;
    return new Date(session.expiresAt).getTime() > Date.now() ? session : null;
  }
}

export const authInterceptor: HttpInterceptorFn = (request, next) => {
  const auth = inject(Auth);
  const token = auth.token();
  const authorized = token ? request.clone({ setHeaders: { Authorization: `Bearer ${token}` } }) : request;
  return next(authorized).pipe(catchError((error: unknown) => {
    if (error instanceof HttpErrorResponse && error.status === 401 && token) {
      auth.logout();
    }
    return throwError(() => error);
  }));
};

export const authGuard: CanActivateFn = () => {
  const auth = inject(Auth);
  return auth.authenticated() || inject(Router).parseUrl('/login');
};

export const roleGuard = (...roles: Role[]): CanActivateFn => () => {
  const auth = inject(Auth);
  return auth.hasAnyRole(...roles) || inject(Router).parseUrl('/');
};
