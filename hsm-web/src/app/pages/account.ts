import { Component, inject } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatChipsModule } from '@angular/material/chips';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { Api } from '../core/api';
import { Auth } from '../core/auth';
import { Feedback } from '../core/feedback';

@Component({
  selector: 'hsm-account',
  imports: [ReactiveFormsModule, MatCardModule, MatFormFieldModule, MatInputModule, MatButtonModule, MatChipsModule],
  template: `
    <h1>Mi cuenta</h1>
    <p class="subtitle">{{ auth.user()?.username }}</p>
    <mat-chip-set>
      @for (role of auth.user()?.roles; track role) { <mat-chip>{{ role }}</mat-chip> }
    </mat-chip-set>
    <mat-card appearance="outlined" class="card">
      <mat-card-header><mat-card-title>Cambiar contraseña</mat-card-title></mat-card-header>
      <mat-card-content>
        <form class="row" [formGroup]="form" (ngSubmit)="change()">
          <mat-form-field appearance="outline">
            <mat-label>Contraseña actual</mat-label>
            <input matInput type="password" formControlName="currentPassword" autocomplete="current-password">
          </mat-form-field>
          <mat-form-field appearance="outline">
            <mat-label>Nueva contraseña</mat-label>
            <input matInput type="password" formControlName="newPassword" autocomplete="new-password">
            <mat-hint>Mínimo 12 caracteres con letras y dígitos</mat-hint>
          </mat-form-field>
          <button mat-flat-button type="submit" [disabled]="form.invalid">Cambiar</button>
        </form>
      </mat-card-content>
    </mat-card>
  `,
  styles: `.card { margin-top: 16px; max-width: 760px; }`,
})
export class AccountPage {
  private readonly api = inject(Api);
  private readonly feedback = inject(Feedback);
  protected readonly auth = inject(Auth);
  protected readonly form = inject(FormBuilder).nonNullable.group({
    currentPassword: ['', Validators.required],
    newPassword: ['', [Validators.required, Validators.minLength(12)]],
  });

  change() {
    const { currentPassword, newPassword } = this.form.getRawValue();
    this.api.changePassword(currentPassword, newPassword).subscribe({
      next: () => {
        this.feedback.success('Contraseña actualizada');
        this.form.reset();
      },
      error: e => this.feedback.error(e),
    });
  }
}
