import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import {
  AuditPage, AuditVerification, CipherMode, ExportedKey, KeyComponent, KeySpec, MacAlgorithm, MacPadding,
  ManagedKey, PinBlockFormat, Role, SecurityModuleStatus, TokenResponse, User,
} from './models';

const API = '/api/v1';

@Injectable({ providedIn: 'root' })
export class Api {
  private readonly http = inject(HttpClient);

  token(username: string, password: string) {
    return this.http.post<TokenResponse>(`${API}/auth/token`, { username, password });
  }

  securityModule() {
    return this.http.get<SecurityModuleStatus>(`${API}/security-module`);
  }

  initialize(componentsRequired: number) {
    return this.http.post<SecurityModuleStatus>(`${API}/security-module/initialization`, { componentsRequired });
  }

  submitComponent(component: string) {
    return this.http.post<SecurityModuleStatus>(`${API}/security-module/components`, { component });
  }

  randomComponent() {
    return this.http.post<KeyComponent>(`${API}/security-module/components/random`, {});
  }

  abortCeremony() {
    return this.http.delete<SecurityModuleStatus>(`${API}/security-module/ceremony`);
  }

  seal() {
    return this.http.post<SecurityModuleStatus>(`${API}/security-module/seal`, {});
  }

  keys() {
    return this.http.get<ManagedKey[]>(`${API}/keys`);
  }

  generateKey(spec: KeySpec) {
    return this.http.post<ManagedKey>(`${API}/keys`, spec);
  }

  importComponents(key: KeySpec, components: string[], expectedCheckValue?: string) {
    return this.http.post<ManagedKey>(`${API}/keys/imports/components`, { key, components, expectedCheckValue });
  }

  importWrapped(key: KeySpec, keyEncryptionKeyId: string, wrappedKey: string, expectedCheckValue?: string) {
    return this.http.post<ManagedKey>(`${API}/keys/imports/wrapped`,
      { key, keyEncryptionKeyId, wrappedKey, expectedCheckValue });
  }

  importKem(key: KeySpec, kemKeyId: string, encapsulation: string, wrappedKey: string, expectedCheckValue?: string) {
    return this.http.post<ManagedKey>(`${API}/keys/imports/kem`,
      { key, kemKeyId, encapsulation, wrappedKey, expectedCheckValue });
  }

  exportWrapped(id: string, keyEncryptionKeyId: string) {
    return this.http.post<ExportedKey>(`${API}/keys/${id}/exports/wrapped`, { keyEncryptionKeyId });
  }

  exportKem(id: string, recipientPublicKey: string) {
    return this.http.post<ExportedKey>(`${API}/keys/${id}/exports/kem`, { recipientPublicKey });
  }

  suspendKey(id: string) {
    return this.http.post<ManagedKey>(`${API}/keys/${id}/suspension`, {});
  }

  reactivateKey(id: string) {
    return this.http.post<ManagedKey>(`${API}/keys/${id}/reactivation`, {});
  }

  destroyKey(id: string) {
    return this.http.delete<ManagedKey>(`${API}/keys/${id}`);
  }

  encrypt(keyId: string, mode: CipherMode, data: string, iv?: string, aad?: string) {
    return this.http.post<{ data: string; iv: string | null }>(`${API}/crypto/encrypt`, { keyId, mode, data, iv, aad });
  }

  decrypt(keyId: string, mode: CipherMode, data: string, iv?: string, aad?: string) {
    return this.http.post<{ data: string; iv: string | null }>(`${API}/crypto/decrypt`, { keyId, mode, data, iv, aad });
  }

  mac(keyId: string, algorithm: MacAlgorithm, padding: MacPadding, data: string) {
    return this.http.post<{ mac: string }>(`${API}/crypto/mac`, { keyId, algorithm, padding, data });
  }

  verifyMac(keyId: string, algorithm: MacAlgorithm, padding: MacPadding, data: string, mac: string) {
    return this.http.post<{ valid: boolean }>(`${API}/crypto/mac/verification`, { keyId, algorithm, padding, data, mac });
  }

  encryptPin(keyId: string, format: PinBlockFormat, pin: string, pan?: string) {
    return this.http.post<{ pinBlock: string }>(`${API}/crypto/pin-blocks`, { keyId, format, pin, pan });
  }

  translatePin(request: {
    sourceKeyId: string; sourceFormat: PinBlockFormat; destinationKeyId: string;
    destinationFormat: PinBlockFormat; pinBlock: string; pan?: string;
  }) {
    return this.http.post<{ pinBlock: string }>(`${API}/crypto/pin-blocks/translation`, request);
  }

  sign(keyId: string, data: string) {
    return this.http.post<{ signature: string }>(`${API}/crypto/signatures`, { keyId, data });
  }

  verifySignature(keyId: string, data: string, signature: string) {
    return this.http.post<{ valid: boolean }>(`${API}/crypto/signatures/verification`, { keyId, data, signature });
  }

  auditEvents(page: number, size: number) {
    return this.http.get<AuditPage>(`${API}/audit-events`, { params: new HttpParams().set('page', page).set('size', size) });
  }

  verifyAudit() {
    return this.http.get<AuditVerification>(`${API}/audit-events/verification`);
  }

  users() {
    return this.http.get<User[]>(`${API}/users`);
  }

  createUser(username: string, password: string, roles: Role[]) {
    return this.http.post<User>(`${API}/users`, { username, password, roles });
  }

  updateUser(id: string, roles: Role[], enabled: boolean) {
    return this.http.put<User>(`${API}/users/${id}`, { roles, enabled });
  }

  changePassword(currentPassword: string, newPassword: string) {
    return this.http.post<void>(`${API}/users/me/password`, { currentPassword, newPassword });
  }
}
