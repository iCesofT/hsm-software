import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, Router, RouterStateSnapshot, UrlTree, provideRouter } from '@angular/router';
import { Auth, authInterceptor, roleGuard } from './auth';
import { TokenResponse } from './models';

const STORAGE_KEY = 'icesoft-hsm.session';

function session(roles: TokenResponse['roles'], expiresInMs: number): TokenResponse {
  return {
    accessToken: 'jwt-token',
    tokenType: 'Bearer',
    expiresAt: new Date(Date.now() + expiresInMs).toISOString(),
    username: 'operator',
    roles,
  };
}

function start(stored: TokenResponse | null) {
  sessionStorage.clear();
  if (stored) {
    sessionStorage.setItem(STORAGE_KEY, JSON.stringify(stored));
  }
  TestBed.resetTestingModule();
  TestBed.configureTestingModule({
    providers: [
      provideRouter([{ path: 'login', children: [] }]),
      provideHttpClient(withInterceptors([authInterceptor])),
      provideHttpClientTesting(),
    ],
  });
  return TestBed.inject(Auth);
}

describe('Auth', () => {
  afterEach(() => sessionStorage.clear());

  it('restores an unexpired session and checks its roles', () => {
    const auth = start(session(['CRYPTO_OPERATOR'], 60_000));

    expect(auth.authenticated()).toBe(true);
    expect(auth.hasAnyRole('AUDITOR', 'CRYPTO_OPERATOR')).toBe(true);
    expect(auth.hasAnyRole('ADMINISTRATOR')).toBe(false);
  });

  it('discards an expired session', () => {
    const auth = start(session(['ADMINISTRATOR'], -1_000));

    expect(auth.authenticated()).toBe(false);
    expect(auth.token()).toBeNull();
  });

  it('sends the bearer token and logs out when the API answers 401', () => {
    const auth = start(session(['CRYPTO_OPERATOR'], 60_000));
    const http = TestBed.inject(HttpClient);
    const backend = TestBed.inject(HttpTestingController);

    http.get('/api/v1/keys').subscribe({ error: () => undefined });
    const request = backend.expectOne('/api/v1/keys');
    expect(request.request.headers.get('Authorization')).toBe('Bearer jwt-token');
    request.flush({}, { status: 401, statusText: 'Unauthorized' });

    expect(auth.authenticated()).toBe(false);
    expect(sessionStorage.getItem(STORAGE_KEY)).toBeNull();
    backend.verify();
  });

  it('redirects users without the required role to the home page', () => {
    start(session(['AUDITOR'], 60_000));
    const guard = (...roles: Parameters<typeof roleGuard>) => TestBed.runInInjectionContext(() =>
      roleGuard(...roles)({} as ActivatedRouteSnapshot, {} as RouterStateSnapshot));

    expect(guard('AUDITOR')).toBe(true);
    const redirect = guard('KEY_MANAGER') as UrlTree;
    expect(TestBed.inject(Router).serializeUrl(redirect)).toBe('/');
  });
});
