import { KeyValuePipe } from '@angular/common';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatTabsModule } from '@angular/material/tabs';
import { Observable } from 'rxjs';
import { Api } from '../core/api';
import { Feedback } from '../core/feedback';
import { HEX_PATTERN, hexToText, textToHex } from '../core/hex';
import { CipherMode, KeyUsage, MacAlgorithm, MacPadding, ManagedKey, PinBlockFormat } from '../core/models';

const hex = Validators.pattern(HEX_PATTERN);

@Component({
  selector: 'hsm-crypto',
  imports: [
    ReactiveFormsModule, KeyValuePipe, MatTabsModule, MatFormFieldModule, MatInputModule, MatSelectModule, MatButtonModule, MatIconModule,
  ],
  templateUrl: './crypto.html',
  styles: `
    .tab { padding-top: 16px; }
    textarea { min-height: 72px; }
    .actions { display: flex; gap: 8px; margin-bottom: 8px; }
  `,
})
export class CryptoPage implements OnInit {
  private readonly api = inject(Api);
  private readonly feedback = inject(Feedback);
  private readonly fb = inject(FormBuilder).nonNullable;
  private readonly keys = signal<ManagedKey[]>([]);

  protected readonly modes: CipherMode[] = ['GCM', 'CBC', 'ECB'];
  protected readonly macAlgorithms: MacAlgorithm[] = ['AES_CMAC', 'ISO9797_1_ALG3', 'HMAC_SHA256'];
  protected readonly paddings: MacPadding[] = ['ISO9797_METHOD_1', 'ISO9797_METHOD_2'];
  protected readonly formats: PinBlockFormat[] = ['ISO_0', 'ISO_1', 'ISO_3', 'ISO_4'];

  protected readonly dataKeys = computed(() => this.usable('DATA_ENCRYPTION'));
  protected readonly macKeys = computed(() => this.usable('MAC'));
  protected readonly pinKeys = computed(() => this.usable('PIN_ENCRYPTION'));
  protected readonly signingKeys = computed(() => this.usable('DIGITAL_SIGNATURE'));

  protected readonly result = signal<Record<string, string>>({});

  protected readonly cipherForm = this.fb.group({
    keyId: ['', Validators.required],
    mode: ['GCM' as CipherMode, Validators.required],
    data: ['', [Validators.required, hex]],
    iv: ['', hex],
    aad: ['', hex],
  });
  protected readonly macForm = this.fb.group({
    keyId: ['', Validators.required],
    algorithm: ['AES_CMAC' as MacAlgorithm, Validators.required],
    padding: ['ISO9797_METHOD_1' as MacPadding],
    data: ['', [Validators.required, hex]],
    mac: ['', hex],
  });
  protected readonly pinForm = this.fb.group({
    keyId: ['', Validators.required],
    format: ['ISO_0' as PinBlockFormat, Validators.required],
    pin: ['', [Validators.required, Validators.pattern(/^\d{4,12}$/)]],
    pan: ['', Validators.pattern(/^\d{12,19}$/)],
  });
  protected readonly translateForm = this.fb.group({
    sourceKeyId: ['', Validators.required],
    sourceFormat: ['ISO_0' as PinBlockFormat, Validators.required],
    destinationKeyId: ['', Validators.required],
    destinationFormat: ['ISO_4' as PinBlockFormat, Validators.required],
    pinBlock: ['', [Validators.required, hex]],
    pan: ['', Validators.pattern(/^\d{12,19}$/)],
  });
  protected readonly signForm = this.fb.group({
    keyId: ['', Validators.required],
    data: ['', [Validators.required, hex]],
    signature: ['', hex],
  });

  ngOnInit() {
    this.api.keys().subscribe({ next: keys => this.keys.set(keys), error: e => this.feedback.error(e) });
  }

  toHex(control: { value: string; setValue(value: string): void }) {
    control.setValue(textToHex(control.value));
  }

  encrypt() {
    const v = this.cipherForm.getRawValue();
    this.show(this.api.encrypt(v.keyId, v.mode, v.data, v.iv || undefined, v.aad || undefined), r => {
      if (r.iv) {
        this.cipherForm.controls.iv.setValue(r.iv);
      }
      return { 'Criptograma': r.data, 'IV': r.iv ?? '—' };
    });
  }

  decrypt() {
    const v = this.cipherForm.getRawValue();
    this.show(this.api.decrypt(v.keyId, v.mode, v.data, v.iv || undefined, v.aad || undefined),
      r => ({ 'Datos (hex)': r.data, 'Datos (texto)': hexToText(r.data) }));
  }

  generateMac() {
    const v = this.macForm.getRawValue();
    this.show(this.api.mac(v.keyId, v.algorithm, v.padding, v.data), r => {
      this.macForm.controls.mac.setValue(r.mac);
      return { 'MAC': r.mac };
    });
  }

  verifyMac() {
    const v = this.macForm.getRawValue();
    this.show(this.api.verifyMac(v.keyId, v.algorithm, v.padding, v.data, v.mac),
      r => ({ 'Verificación': r.valid ? 'MAC válido' : 'MAC NO válido' }));
  }

  encryptPin() {
    const v = this.pinForm.getRawValue();
    this.show(this.api.encryptPin(v.keyId, v.format, v.pin, v.pan || undefined), r => {
      this.translateForm.patchValue({ sourceKeyId: v.keyId, sourceFormat: v.format, pinBlock: r.pinBlock, pan: v.pan });
      return { 'PIN block': r.pinBlock };
    });
    this.pinForm.controls.pin.reset();
  }

  translatePin() {
    const v = this.translateForm.getRawValue();
    this.show(this.api.translatePin({ ...v, pan: v.pan || undefined }), r => ({ 'PIN block traducido': r.pinBlock }));
  }

  sign() {
    const v = this.signForm.getRawValue();
    this.show(this.api.sign(v.keyId, v.data), r => {
      this.signForm.controls.signature.setValue(r.signature);
      return { 'Firma ML-DSA': r.signature };
    });
  }

  verifySignature() {
    const v = this.signForm.getRawValue();
    this.show(this.api.verifySignature(v.keyId, v.data, v.signature),
      r => ({ 'Verificación': r.valid ? 'Firma válida' : 'Firma NO válida' }));
  }

  private usable(usage: KeyUsage) {
    return this.keys().filter(k => k.usage === usage && k.status === 'ACTIVE');
  }

  private show<T>(request: Observable<T>, render: (response: T) => Record<string, string>) {
    this.result.set({});
    request.subscribe({ next: r => this.result.set(render(r)), error: e => this.feedback.error(e) });
  }
}
