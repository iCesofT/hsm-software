import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { Router } from '@angular/router';
import { Auth } from '../core/auth';
import { Feedback } from '../core/feedback';

@Component({
  selector: 'hsm-login',
  imports: [ReactiveFormsModule, MatCardModule, MatFormFieldModule, MatInputModule, MatButtonModule, MatIconModule],
  template: `
    <div class="page">
      <mat-card appearance="outlined" class="card">
        <mat-card-header>
          <mat-icon mat-card-avatar class="avatar">memory</mat-icon>
          <mat-card-title>iCesofT HSM</mat-card-title>
          <mat-card-subtitle>Módulo de seguridad software</mat-card-subtitle>
        </mat-card-header>
        <form [formGroup]="form" (ngSubmit)="submit()">
          <mat-card-content>
            <mat-form-field appearance="outline">
              <mat-label>Usuario</mat-label>
              <input matInput formControlName="username" autocomplete="username" required>
            </mat-form-field>
            <mat-form-field appearance="outline">
              <mat-label>Contraseña</mat-label>
              <input matInput type="password" formControlName="password" autocomplete="current-password" required>
            </mat-form-field>
          </mat-card-content>
          <mat-card-actions align="end">
            <button mat-flat-button type="submit" [disabled]="form.invalid || busy()">Entrar</button>
          </mat-card-actions>
        </form>
      </mat-card>
    </div>
  `,
  styles: `
    .page { min-height: 100vh; display: grid; place-items: center; background: var(--mat-sys-surface-container-low); }
    .card { width: min(400px, 92vw); padding: 8px; }
    .avatar { color: var(--mat-sys-primary); font-size: 40px; width: 40px; height: 40px; }
    mat-form-field { width: 100%; }
    mat-card-content { padding-top: 16px; }
  `,
})
export class LoginPage {
  private readonly auth = inject(Auth);
  private readonly router = inject(Router);
  private readonly feedback = inject(Feedback);
  protected readonly busy = signal(false);
  protected readonly form = inject(FormBuilder).nonNullable.group({
    username: ['', Validators.required],
    password: ['', Validators.required],
  });

  submit() {
    const { username, password } = this.form.getRawValue();
    this.busy.set(true);
    this.auth.login(username, password).subscribe({
      next: () => this.router.navigateByUrl('/'),
      error: error => {
        this.busy.set(false);
        this.feedback.error(error);
      },
    });
  }
}
