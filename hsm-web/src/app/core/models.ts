export type Role = 'ADMINISTRATOR' | 'KEY_CUSTODIAN' | 'KEY_MANAGER' | 'CRYPTO_OPERATOR' | 'AUDITOR';
export const ROLES: Role[] = ['ADMINISTRATOR', 'KEY_CUSTODIAN', 'KEY_MANAGER', 'CRYPTO_OPERATOR', 'AUDITOR'];

export type KeyAlgorithm =
  | 'TDES_2KEY' | 'TDES_3KEY' | 'AES_128' | 'AES_192' | 'AES_256' | 'HMAC_SHA256'
  | 'ML_KEM_768' | 'ML_KEM_1024' | 'ML_DSA_65' | 'ML_DSA_87';
export type KeyUsage =
  | 'KEY_ENCRYPTION' | 'PIN_ENCRYPTION' | 'MAC' | 'DATA_ENCRYPTION' | 'KEY_ENCAPSULATION' | 'DIGITAL_SIGNATURE';
export type KeyStatus = 'ACTIVE' | 'SUSPENDED' | 'DESTROYED';
export type SecurityModuleState = 'UNINITIALIZED' | 'SEALED' | 'OPERATIONAL';
export type CipherMode = 'ECB' | 'CBC' | 'GCM';
export type MacAlgorithm = 'ISO9797_1_ALG3' | 'AES_CMAC' | 'HMAC_SHA256';
export type MacPadding = 'ISO9797_METHOD_1' | 'ISO9797_METHOD_2';
export type PinBlockFormat = 'ISO_0' | 'ISO_1' | 'ISO_3' | 'ISO_4';

export const ALGORITHMS_BY_USAGE: Record<KeyUsage, KeyAlgorithm[]> = {
  KEY_ENCRYPTION: ['TDES_2KEY', 'TDES_3KEY', 'AES_128', 'AES_192', 'AES_256'],
  PIN_ENCRYPTION: ['TDES_2KEY', 'TDES_3KEY', 'AES_128', 'AES_192', 'AES_256'],
  MAC: ['TDES_2KEY', 'TDES_3KEY', 'AES_128', 'AES_192', 'AES_256', 'HMAC_SHA256'],
  DATA_ENCRYPTION: ['TDES_2KEY', 'TDES_3KEY', 'AES_128', 'AES_192', 'AES_256'],
  KEY_ENCAPSULATION: ['ML_KEM_768', 'ML_KEM_1024'],
  DIGITAL_SIGNATURE: ['ML_DSA_65', 'ML_DSA_87'],
};

export interface TokenResponse {
  accessToken: string;
  tokenType: string;
  expiresAt: string;
  username: string;
  roles: Role[];
}

export interface SecurityModuleStatus {
  state: SecurityModuleState;
  masterKeyCheckValue: string | null;
  componentsRequired: number | null;
  establishedAt: string | null;
  ceremonyComponentsSubmitted: number | null;
  ceremonyComponentsRequired: number | null;
  ceremonyCustodians: string[];
}

export interface KeyComponent {
  component: string;
  checkValue: string;
}

export interface ManagedKey {
  id: string;
  alias: string;
  algorithm: KeyAlgorithm;
  usage: KeyUsage;
  origin: string;
  status: KeyStatus;
  checkValue: string;
  postQuantum: boolean;
  publicKey: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface KeySpec {
  alias: string;
  algorithm: KeyAlgorithm;
  usage: KeyUsage;
}

export interface ExportedKey {
  wrappedKey: string;
  encapsulation: string | null;
  checkValue: string;
}

export interface AuditEvent {
  sequence: number;
  occurredAt: string;
  actor: string;
  action: string;
  target: string;
  outcome: 'SUCCESS' | 'FAILURE';
  details: string;
  hash: string;
}

export interface AuditPage {
  events: AuditEvent[];
  total: number;
  page: number;
  size: number;
}

export interface AuditVerification {
  intact: boolean;
  eventsVerified: number;
  firstBrokenSequence: number | null;
}

export interface User {
  id: string;
  username: string;
  roles: Role[];
  enabled: boolean;
  createdAt: string;
}
