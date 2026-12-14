import http from 'k6/http';
import { check, fail } from 'k6';
import { randomBytes } from 'k6/crypto';

const controlUrl = __ENV.CONTROL_URL || 'http://localhost:8080';
const cryptoUrl = __ENV.CRYPTO_URL || controlUrl;
const json = { headers: { 'Content-Type': 'application/json' } };

export const options = {
  scenarios: {
    mac: {
      executor: 'constant-arrival-rate',
      rate: Number(__ENV.RATE || 500),
      timeUnit: '1s',
      duration: __ENV.DURATION || '30s',
      preAllocatedVUs: Number(__ENV.VUS || 50),
      maxVUs: Number(__ENV.MAX_VUS || 200),
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.001'],
    'http_req_duration{operation:mac}': [`p(99)<${__ENV.P99_MS || 50}`],
  },
};

function hex(buffer) {
  return Array.from(new Uint8Array(buffer), (b) => b.toString(16).padStart(2, '0')).join('');
}

export function setup() {
  const login = http.post(`${controlUrl}/api/v1/auth/token`,
    JSON.stringify({ username: __ENV.USERNAME, password: __ENV.PASSWORD }), json);
  if (login.status !== 200) {
    fail(`login failed with ${login.status}`);
  }
  const token = login.json('accessToken');
  let keyId = __ENV.KEY_ID;
  if (!keyId) {
    const key = http.post(`${controlUrl}/api/v1/keys`,
      JSON.stringify({ alias: `load-mac-${Date.now()}`, algorithm: 'AES_256', usage: 'MAC' }),
      { headers: { ...json.headers, Authorization: `Bearer ${token}` } });
    if (key.status !== 201) {
      fail(`key generation failed with ${key.status}`);
    }
    keyId = key.json('id');
  }
  return { token, keyId };
}

export default function (data) {
  const response = http.post(`${cryptoUrl}/api/v1/crypto/mac`,
    JSON.stringify({ keyId: data.keyId, algorithm: 'AES_CMAC', data: hex(randomBytes(64)) }),
    { headers: { ...json.headers, Authorization: `Bearer ${data.token}` }, tags: { operation: 'mac' } });
  check(response, { 'MAC generated': (r) => r.status === 200 });
}
