import { DatePipe } from '@angular/common';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatChipsModule } from '@angular/material/chips';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { Api } from '../core/api';
import { Auth } from '../core/auth';
import { Feedback } from '../core/feedback';
import { KeyComponent, SecurityModuleStatus } from '../core/models';

@Component({
  selector: 'hsm-security-module',
  imports: [
    ReactiveFormsModule, DatePipe, MatCardModule, MatButtonModule, MatFormFieldModule, MatInputModule,
    MatIconModule, MatProgressBarModule, MatChipsModule,
  ],
  template: `
    <h1>Módulo de seguridad</h1>
    <p class="subtitle">La clave maestra (LMK, AES-256) se forma con componentes de varios custodios y nunca se persiste.</p>

    @if (status(); as s) {
      <div class="grid">
        <mat-card appearance="outlined">
          <mat-card-header>
            <mat-icon mat-card-avatar [class]="'status-' + s.state">{{ stateIcon() }}</mat-icon>
            <mat-card-title [class]="'status-' + s.state">{{ stateLabel() }}</mat-card-title>
            <mat-card-subtitle>Estado actual</mat-card-subtitle>
          </mat-card-header>
          <mat-card-content>
            @if (s.masterKeyCheckValue) {
              <p>KCV de la LMK: <span class="mono">{{ s.masterKeyCheckValue }}</span></p>
              <p>Componentes requeridos: {{ s.componentsRequired }}</p>
              <p>Establecida: {{ s.establishedAt | date: 'medium' }}</p>
            } @else {
              <p>No se ha establecido ninguna clave maestra.</p>
            }
          </mat-card-content>
          @if (auth.hasAnyRole('ADMINISTRATOR') && s.state === 'OPERATIONAL') {
            <mat-card-actions align="end">
              <button mat-stroked-button (click)="seal()"><mat-icon>lock</mat-icon> Sellar</button>
            </mat-card-actions>
          }
        </mat-card>

        @if (s.ceremonyComponentsRequired) {
          <mat-card appearance="outlined">
            <mat-card-header>
              <mat-card-title>Ceremonia en curso</mat-card-title>
              <mat-card-subtitle>{{ s.ceremonyComponentsSubmitted }} de {{ s.ceremonyComponentsRequired }} componentes</mat-card-subtitle>
            </mat-card-header>
            <mat-card-content>
              <mat-progress-bar mode="determinate" [value]="progress()" />
              <mat-chip-set class="custodians">
                @for (custodian of s.ceremonyCustodians; track custodian) {
                  <mat-chip><mat-icon matChipAvatar>person</mat-icon>{{ custodian }}</mat-chip>
                }
              </mat-chip-set>
            </mat-card-content>
            @if (auth.hasAnyRole('ADMINISTRATOR')) {
              <mat-card-actions align="end">
                <button mat-button (click)="abort()">Cancelar ceremonia</button>
              </mat-card-actions>
            }
          </mat-card>
        }
      </div>

      @if (s.state === 'UNINITIALIZED' && !s.ceremonyComponentsRequired && auth.hasAnyRole('ADMINISTRATOR')) {
        <mat-card appearance="outlined" class="section">
          <mat-card-header><mat-card-title>Inicializar la clave maestra</mat-card-title></mat-card-header>
          <mat-card-content>
            <form class="row" [formGroup]="initForm" (ngSubmit)="initialize()">
              <mat-form-field appearance="outline">
                <mat-label>Componentes requeridos</mat-label>
                <input matInput type="number" min="2" max="9" formControlName="componentsRequired">
                <mat-hint>Cada componente debe introducirlo un custodio distinto</mat-hint>
              </mat-form-field>
              <button mat-flat-button type="submit" [disabled]="initForm.invalid">Iniciar ceremonia</button>
            </form>
          </mat-card-content>
        </mat-card>
      }

      @if (acceptsComponents() && auth.hasAnyRole('KEY_CUSTODIAN')) {
        <mat-card appearance="outlined" class="section">
          <mat-card-header>
            <mat-card-title>{{ s.state === 'SEALED' ? 'Desellar' : 'Aportar componente' }}</mat-card-title>
            <mat-card-subtitle>Componente de 32 bytes en hexadecimal (64 caracteres)</mat-card-subtitle>
          </mat-card-header>
          <mat-card-content>
            <form class="row" [formGroup]="componentForm" (ngSubmit)="submitComponent()">
              <mat-form-field appearance="outline">
                <mat-label>Componente</mat-label>
                <input matInput type="password" formControlName="component" autocomplete="off" class="mono">
              </mat-form-field>
              <button mat-flat-button type="submit" [disabled]="componentForm.invalid">Enviar</button>
              @if (s.state === 'UNINITIALIZED') {
                <button mat-stroked-button type="button" (click)="generate()">Generar aleatorio</button>
              }
            </form>
            @if (generated(); as g) {
              <div class="output">
                <p>Anote este componente y su KCV en un lugar seguro. No se volverá a mostrar.</p>
                <p class="mono">{{ g.component }}</p>
                <p>KCV: <span class="mono">{{ g.checkValue }}</span></p>
              </div>
            }
          </mat-card-content>
        </mat-card>
      }
    }
  `,
  styles: `
    .section { margin-top: 16px; }
    .custodians { margin-top: 12px; display: block; }
    mat-card-content p { margin: 4px 0; }
  `,
})
export class SecurityModulePage implements OnInit {
  private readonly api = inject(Api);
  private readonly feedback = inject(Feedback);
  private readonly fb = inject(FormBuilder).nonNullable;
  protected readonly auth = inject(Auth);
  protected readonly status = signal<SecurityModuleStatus | null>(null);
  protected readonly generated = signal<KeyComponent | null>(null);

  protected readonly initForm = this.fb.group({
    componentsRequired: [2, [Validators.required, Validators.min(2), Validators.max(9)]],
  });
  protected readonly componentForm = this.fb.group({
    component: ['', [Validators.required, Validators.pattern(/^[0-9A-Fa-f]{64}$/)]],
  });

  protected readonly progress = computed(() => {
    const s = this.status();
    return s?.ceremonyComponentsRequired ? 100 * (s.ceremonyComponentsSubmitted ?? 0) / s.ceremonyComponentsRequired : 0;
  });
  protected readonly acceptsComponents = computed(() => {
    const s = this.status();
    return s?.state === 'SEALED' || (s?.state === 'UNINITIALIZED' && !!s.ceremonyComponentsRequired);
  });
  protected readonly stateLabel = computed(() => ({
    UNINITIALIZED: 'Sin inicializar', SEALED: 'Sellado', OPERATIONAL: 'Operativo',
  })[this.status()?.state ?? 'SEALED']);
  protected readonly stateIcon = computed(() => ({
    UNINITIALIZED: 'new_releases', SEALED: 'lock', OPERATIONAL: 'verified_user',
  })[this.status()?.state ?? 'SEALED']);

  ngOnInit() {
    this.refresh();
  }

  refresh() {
    this.api.securityModule().subscribe({ next: s => this.status.set(s), error: e => this.feedback.error(e) });
  }

  initialize() {
    this.handle(this.api.initialize(this.initForm.getRawValue().componentsRequired), 'Ceremonia iniciada');
  }

  submitComponent() {
    this.handle(this.api.submitComponent(this.componentForm.getRawValue().component), 'Componente aceptado');
    this.componentForm.reset();
    this.generated.set(null);
  }

  generate() {
    this.api.randomComponent().subscribe({
      next: component => {
        this.generated.set(component);
        this.componentForm.setValue({ component: component.component });
      },
      error: e => this.feedback.error(e),
    });
  }

  abort() {
    this.handle(this.api.abortCeremony(), 'Ceremonia cancelada');
  }

  seal() {
    if (confirm('¿Sellar el módulo? Las operaciones criptográficas se detendrán hasta que los custodios lo desellen.')) {
      this.handle(this.api.seal(), 'Módulo sellado');
    }
  }

  private handle(request: ReturnType<Api['seal']>, message: string) {
    request.subscribe({
      next: s => {
        this.status.set(s);
        this.feedback.success(message);
      },
      error: e => {
        this.feedback.error(e);
        this.refresh();
      },
    });
  }
}
