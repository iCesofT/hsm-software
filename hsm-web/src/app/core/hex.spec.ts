import { HEX_PATTERN, hexToText, textToHex } from './hex';

describe('hex conversion', () => {
  it('encodes text as uppercase UTF-8 hexadecimal', () => {
    expect(textToHex('ISO8583')).toBe('49534F38353833');
    expect(textToHex('año')).toBe('61C3B16F');
  });

  it('decodes hexadecimal back to the original text', () => {
    expect(hexToText('61C3B16F')).toBe('año');
    expect(hexToText(textToHex('PIN 1234 · €'))).toBe('PIN 1234 · €');
    expect(hexToText('')).toBe('');
  });

  it('accepts only whole bytes of hexadecimal digits', () => {
    expect(HEX_PATTERN.test('00ffAB')).toBe(true);
    expect(HEX_PATTERN.test('')).toBe(true);
    expect(HEX_PATTERN.test('abc')).toBe(false);
    expect(HEX_PATTERN.test('zz')).toBe(false);
  });
});
