import { Clipboard } from '@angular/cdk/clipboard';
import { DatePipe } from '@angular/common';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatExpansionModule } from '@angular/material/expansion';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatMenuModule } from '@angular/material/menu';
import { MatSelectModule } from '@angular/material/select';
import { MatTableModule } from '@angular/material/table';
import { MatTabsModule } from '@angular/material/tabs';
import { MatTooltipModule } from '@angular/material/tooltip';
import { Observable } from 'rxjs';
import { Api } from '../core/api';
import { Auth } from '../core/auth';
import { Feedback } from '../core/feedback';
import { HEX_PATTERN } from '../core/hex';
import { ALGORITHMS_BY_USAGE, ExportedKey, KeySpec, KeyUsage, ManagedKey } from '../core/models';

const USAGES = Object.keys(ALGORITHMS_BY_USAGE) as KeyUsage[];
const SYMMETRIC_USAGES: KeyUsage[] = ['KEY_ENCRYPTION', 'PIN_ENCRYPTION', 'MAC', 'DATA_ENCRYPTION'];
const ALIAS_PATTERN = /^[A-Za-z0-9][A-Za-z0-9._-]{0,63}$/;

@Component({
  selector: 'hsm-keys',
  imports: [
    ReactiveFormsModule, DatePipe, MatTableModule, MatButtonModule, MatIconModule, MatMenuModule, MatCardModule,
    MatExpansionModule, MatFormFieldModule, MatInputModule, MatSelectModule, MatTabsModule, MatTooltipModule,
  ],
  templateUrl: './keys.html',
  styles: `
    table { width: 100%; }
    .panels { margin-bottom: 16px; display: block; }
    .export { margin-top: 16px; }
    .pq { font-size: 18px; vertical-align: middle; color: var(--mat-sys-tertiary); }
    textarea { min-height: 64px; }
  `,
})
export class KeysPage implements OnInit {
  private readonly api = inject(Api);
  private readonly feedback = inject(Feedback);
  private readonly clipboard = inject(Clipboard);
  private readonly fb = inject(FormBuilder).nonNullable;
  protected readonly auth = inject(Auth);

  protected readonly usages = USAGES;
  protected readonly symmetricUsages = SYMMETRIC_USAGES;
  protected readonly algorithmsByUsage = ALGORITHMS_BY_USAGE;
  protected readonly columns = ['alias', 'algorithm', 'usage', 'status', 'checkValue', 'createdAt', 'actions'];
  protected readonly keys = signal<ManagedKey[]>([]);
  protected readonly selected = signal<ManagedKey | null>(null);
  protected readonly exported = signal<ExportedKey | null>(null);
  protected readonly canManage = computed(() => this.auth.hasAnyRole('KEY_MANAGER'));
  protected readonly canImportComponents = computed(() => this.auth.hasAnyRole('KEY_CUSTODIAN'));
  protected readonly keks = computed(() => this.keys().filter(k => k.usage === 'KEY_ENCRYPTION' && k.status === 'ACTIVE'));
  protected readonly kemKeys = computed(() => this.keys().filter(k => k.usage === 'KEY_ENCAPSULATION' && k.status === 'ACTIVE'));

  protected readonly generateForm = this.specForm(USAGES);
  protected readonly generateUsage = toSignal(this.generateForm.controls.usage.valueChanges, { initialValue: 'DATA_ENCRYPTION' as KeyUsage });

  protected readonly importForm = this.fb.group({
    key: this.specForm(SYMMETRIC_USAGES),
    components: [''],
    keyEncryptionKeyId: [''],
    kemKeyId: [''],
    wrappedKey: ['', Validators.pattern(HEX_PATTERN)],
    encapsulation: ['', Validators.pattern(HEX_PATTERN)],
    expectedCheckValue: ['', Validators.pattern(HEX_PATTERN)],
  });
  protected readonly importUsage = toSignal(this.importForm.controls.key.controls.usage.valueChanges, { initialValue: 'DATA_ENCRYPTION' as KeyUsage });

  protected readonly exportForm = this.fb.group({
    keyEncryptionKeyId: [''],
    recipientPublicKey: ['', Validators.pattern(HEX_PATTERN)],
  });

  constructor() {
    this.keepAlgorithmConsistent(this.generateForm);
    this.keepAlgorithmConsistent(this.importForm.controls.key);
  }

  ngOnInit() {
    this.load();
  }

  load() {
    this.api.keys().subscribe({ next: keys => this.keys.set(keys), error: e => this.feedback.error(e) });
  }

  generate() {
    this.run(this.api.generateKey(this.generateForm.getRawValue()), key => `Clave ${key.alias} generada (KCV ${key.checkValue})`);
  }

  importFromComponents() {
    const value = this.importForm.getRawValue();
    const components = value.components.split(/[\s,;]+/).filter(Boolean);
    this.run(this.api.importComponents(value.key, components, value.expectedCheckValue || undefined),
      key => `Clave ${key.alias} importada (KCV ${key.checkValue})`);
  }

  importWrapped() {
    const value = this.importForm.getRawValue();
    this.run(this.api.importWrapped(value.key, value.keyEncryptionKeyId, value.wrappedKey, value.expectedCheckValue || undefined),
      key => `Clave ${key.alias} importada (KCV ${key.checkValue})`);
  }

  importKem() {
    const value = this.importForm.getRawValue();
    this.run(this.api.importKem(value.key, value.kemKeyId, value.encapsulation, value.wrappedKey,
      value.expectedCheckValue || undefined), key => `Clave ${key.alias} importada vía ML-KEM (KCV ${key.checkValue})`);
  }

  select(key: ManagedKey) {
    this.selected.set(key);
    this.exported.set(null);
    this.exportForm.reset();
  }

  exportWrapped() {
    const key = this.selected();
    if (key) {
      this.api.exportWrapped(key.id, this.exportForm.getRawValue().keyEncryptionKeyId)
        .subscribe({ next: e => this.exported.set(e), error: e => this.feedback.error(e) });
    }
  }

  exportKem() {
    const key = this.selected();
    if (key) {
      this.api.exportKem(key.id, this.exportForm.getRawValue().recipientPublicKey)
        .subscribe({ next: e => this.exported.set(e), error: e => this.feedback.error(e) });
    }
  }

  suspend(key: ManagedKey) {
    this.run(this.api.suspendKey(key.id), k => `Clave ${k.alias} suspendida`);
  }

  reactivate(key: ManagedKey) {
    this.run(this.api.reactivateKey(key.id), k => `Clave ${k.alias} reactivada`);
  }

  destroy(key: ManagedKey) {
    if (confirm(`¿Destruir la clave ${key.alias}? El material se borra de forma irreversible.`)) {
      this.run(this.api.destroyKey(key.id), k => `Clave ${k.alias} destruida`);
    }
  }

  copy(value: string | null) {
    if (value && this.clipboard.copy(value)) {
      this.feedback.success('Copiado al portapapeles');
    }
  }

  private specForm(usages: KeyUsage[]) {
    return this.fb.group({
      alias: ['', [Validators.required, Validators.pattern(ALIAS_PATTERN)]],
      usage: [usages.includes('DATA_ENCRYPTION') ? 'DATA_ENCRYPTION' as KeyUsage : usages[0], Validators.required],
      algorithm: ['AES_256' as KeySpec['algorithm'], Validators.required],
    });
  }

  private keepAlgorithmConsistent(form: ReturnType<KeysPage['specForm']>) {
    form.controls.usage.valueChanges.pipe(takeUntilDestroyed()).subscribe(usage => {
      const allowed = ALGORITHMS_BY_USAGE[usage];
      if (!allowed.includes(form.controls.algorithm.value)) {
        form.controls.algorithm.setValue(allowed[allowed.length - 1]);
      }
    });
  }

  private run(request: Observable<ManagedKey>, message: (key: ManagedKey) => string) {
    request.subscribe({
      next: key => {
        this.feedback.success(message(key));
        this.load();
      },
      error: e => this.feedback.error(e),
    });
  }
}
