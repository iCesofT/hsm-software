import { DatePipe } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatTableModule } from '@angular/material/table';
import { MatTooltipModule } from '@angular/material/tooltip';
import { Api } from '../core/api';
import { Feedback } from '../core/feedback';
import { AuditEvent, AuditVerification } from '../core/models';

@Component({
  selector: 'hsm-audit',
  imports: [DatePipe, MatTableModule, MatPaginatorModule, MatButtonModule, MatIconModule, MatTooltipModule],
  template: `
    <h1>Auditoría</h1>
    <p class="subtitle">Registro encadenado con SHA3-256: cada evento incluye el hash del anterior, así que cualquier alteración o borrado rompe la cadena.</p>

    <div class="row verify">
      <button mat-flat-button (click)="verify()"><mat-icon>fact_check</mat-icon> Verificar integridad</button>
      @if (verification(); as v) {
        @if (v.intact) {
          <span class="ok"><mat-icon>verified</mat-icon> Cadena íntegra · {{ v.eventsVerified }} eventos verificados</span>
        } @else {
          <span class="bad"><mat-icon>gpp_bad</mat-icon> Cadena rota en el evento #{{ v.firstBrokenSequence }}</span>
        }
      }
    </div>

    <table mat-table [dataSource]="events()">
      <ng-container matColumnDef="sequence">
        <th mat-header-cell *matHeaderCellDef>#</th>
        <td mat-cell *matCellDef="let e">{{ e.sequence }}</td>
      </ng-container>
      <ng-container matColumnDef="occurredAt">
        <th mat-header-cell *matHeaderCellDef>Fecha</th>
        <td mat-cell *matCellDef="let e">{{ e.occurredAt | date: 'medium' }}</td>
      </ng-container>
      <ng-container matColumnDef="actor">
        <th mat-header-cell *matHeaderCellDef>Actor</th>
        <td mat-cell *matCellDef="let e">{{ e.actor }}</td>
      </ng-container>
      <ng-container matColumnDef="action">
        <th mat-header-cell *matHeaderCellDef>Acción</th>
        <td mat-cell *matCellDef="let e">{{ e.action }}</td>
      </ng-container>
      <ng-container matColumnDef="target">
        <th mat-header-cell *matHeaderCellDef>Objeto</th>
        <td mat-cell *matCellDef="let e" class="mono">{{ e.target }}</td>
      </ng-container>
      <ng-container matColumnDef="outcome">
        <th mat-header-cell *matHeaderCellDef>Resultado</th>
        <td mat-cell *matCellDef="let e" [class]="e.outcome === 'SUCCESS' ? 'ok' : 'bad'" [matTooltip]="e.details">
          {{ e.outcome === 'SUCCESS' ? 'Éxito' : 'Fallo' }}
        </td>
      </ng-container>
      <ng-container matColumnDef="hash">
        <th mat-header-cell *matHeaderCellDef>Hash</th>
        <td mat-cell *matCellDef="let e" class="mono" [matTooltip]="e.hash">{{ e.hash.substring(0, 12) }}…</td>
      </ng-container>
      <tr mat-header-row *matHeaderRowDef="columns"></tr>
      <tr mat-row *matRowDef="let row; columns: columns"></tr>
    </table>
    <mat-paginator [length]="total()" [pageSize]="size()" [pageSizeOptions]="[25, 50, 100]" (page)="page($event)" />
  `,
  styles: `
    table { width: 100%; }
    .verify { align-items: center; margin-bottom: 16px; }
    .verify span { display: inline-flex; gap: 6px; align-items: center; }
  `,
})
export class AuditPage implements OnInit {
  private readonly api = inject(Api);
  private readonly feedback = inject(Feedback);
  protected readonly columns = ['sequence', 'occurredAt', 'actor', 'action', 'target', 'outcome', 'hash'];
  protected readonly events = signal<AuditEvent[]>([]);
  protected readonly total = signal(0);
  protected readonly size = signal(50);
  protected readonly verification = signal<AuditVerification | null>(null);

  ngOnInit() {
    this.load(0);
  }

  page(event: PageEvent) {
    this.size.set(event.pageSize);
    this.load(event.pageIndex);
  }

  verify() {
    this.api.verifyAudit().subscribe({ next: v => this.verification.set(v), error: e => this.feedback.error(e) });
  }

  private load(page: number) {
    this.api.auditEvents(page, this.size()).subscribe({
      next: result => {
        this.events.set(result.events);
        this.total.set(result.total);
      },
      error: e => this.feedback.error(e),
    });
  }
}
