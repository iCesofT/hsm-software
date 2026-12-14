import { DatePipe } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatCardModule } from '@angular/material/card';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';
import { MatTableModule } from '@angular/material/table';
import { Api } from '../core/api';
import { Feedback } from '../core/feedback';
import { ROLES, Role, User } from '../core/models';

@Component({
  selector: 'hsm-users',
  imports: [
    ReactiveFormsModule, DatePipe, MatTableModule, MatCardModule, MatFormFieldModule, MatInputModule, MatSelectModule,
    MatButtonModule, MatSlideToggleModule,
  ],
  template: `
    <h1>Usuarios</h1>
    <p class="subtitle">Separación de funciones: custodios, gestores de claves, operadores y auditores son roles distintos.</p>

    <mat-card appearance="outlined" class="create">
      <mat-card-header><mat-card-title>Nuevo usuario</mat-card-title></mat-card-header>
      <mat-card-content>
        <form class="row" [formGroup]="form" (ngSubmit)="create()">
          <mat-form-field appearance="outline">
            <mat-label>Usuario</mat-label>
            <input matInput formControlName="username" autocomplete="off">
          </mat-form-field>
          <mat-form-field appearance="outline">
            <mat-label>Contraseña inicial</mat-label>
            <input matInput type="password" formControlName="password" autocomplete="new-password">
            <mat-hint>Mínimo 12 caracteres con letras y dígitos</mat-hint>
          </mat-form-field>
          <mat-form-field appearance="outline">
            <mat-label>Roles</mat-label>
            <mat-select formControlName="roles" multiple>
              @for (role of roles; track role) { <mat-option [value]="role">{{ role }}</mat-option> }
            </mat-select>
          </mat-form-field>
          <button mat-flat-button type="submit" [disabled]="form.invalid">Crear</button>
        </form>
      </mat-card-content>
    </mat-card>

    <table mat-table [dataSource]="users()">
      <ng-container matColumnDef="username">
        <th mat-header-cell *matHeaderCellDef>Usuario</th>
        <td mat-cell *matCellDef="let user">{{ user.username }}</td>
      </ng-container>
      <ng-container matColumnDef="roles">
        <th mat-header-cell *matHeaderCellDef>Roles</th>
        <td mat-cell *matCellDef="let user">
          <mat-form-field appearance="outline" subscriptSizing="dynamic" class="roles">
            <mat-select multiple [value]="user.roles" (selectionChange)="update(user, $event.value, user.enabled)">
              @for (role of roles; track role) { <mat-option [value]="role">{{ role }}</mat-option> }
            </mat-select>
          </mat-form-field>
        </td>
      </ng-container>
      <ng-container matColumnDef="enabled">
        <th mat-header-cell *matHeaderCellDef>Activo</th>
        <td mat-cell *matCellDef="let user">
          <mat-slide-toggle [checked]="user.enabled" (change)="update(user, user.roles, $event.checked)" />
        </td>
      </ng-container>
      <ng-container matColumnDef="createdAt">
        <th mat-header-cell *matHeaderCellDef>Alta</th>
        <td mat-cell *matCellDef="let user">{{ user.createdAt | date: 'short' }}</td>
      </ng-container>
      <tr mat-header-row *matHeaderRowDef="columns"></tr>
      <tr mat-row *matRowDef="let row; columns: columns"></tr>
    </table>
  `,
  styles: `
    .create { margin-bottom: 16px; }
    table { width: 100%; }
    .roles { width: 100%; max-width: 420px; padding: 4px 0; }
  `,
})
export class UsersPage implements OnInit {
  private readonly api = inject(Api);
  private readonly feedback = inject(Feedback);
  protected readonly roles = ROLES;
  protected readonly columns = ['username', 'roles', 'enabled', 'createdAt'];
  protected readonly users = signal<User[]>([]);
  protected readonly form = inject(FormBuilder).nonNullable.group({
    username: ['', [Validators.required, Validators.pattern(/^[a-z0-9][a-z0-9._-]{2,49}$/)]],
    password: ['', [Validators.required, Validators.minLength(12)]],
    roles: [[] as Role[], Validators.required],
  });

  ngOnInit() {
    this.load();
  }

  create() {
    const { username, password, roles } = this.form.getRawValue();
    this.api.createUser(username, password, roles).subscribe({
      next: user => {
        this.feedback.success(`Usuario ${user.username} creado`);
        this.form.reset();
        this.load();
      },
      error: e => this.feedback.error(e),
    });
  }

  update(user: User, roles: Role[], enabled: boolean) {
    this.api.updateUser(user.id, roles, enabled).subscribe({
      next: updated => this.feedback.success(`Usuario ${updated.username} actualizado`),
      error: e => {
        this.feedback.error(e);
        this.load();
      },
    });
  }

  private load() {
    this.api.users().subscribe({ next: users => this.users.set(users), error: e => this.feedback.error(e) });
  }
}
