const encoder = new TextEncoder();
const decoder = new TextDecoder();

export function textToHex(text: string): string {
  return Array.from(encoder.encode(text), b => b.toString(16).padStart(2, '0')).join('').toUpperCase();
}

export function hexToText(hex: string): string {
  const bytes = new Uint8Array((hex.match(/.{2}/g) ?? []).map(b => parseInt(b, 16)));
  return decoder.decode(bytes);
}

export const HEX_PATTERN = /^([0-9A-Fa-f]{2})*$/;
