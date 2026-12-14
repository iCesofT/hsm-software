import { HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { MatSnackBar } from '@angular/material/snack-bar';

@Injectable({ providedIn: 'root' })
export class Feedback {
  private readonly snackBar = inject(MatSnackBar);

  success(message: string) {
    this.snackBar.open(message, 'OK', { duration: 3500 });
  }

  error(error: unknown) {
    this.snackBar.open(Feedback.describe(error), 'Cerrar', { duration: 8000, panelClass: 'snack-error' });
  }

  static describe(error: unknown): string {
    if (error instanceof HttpErrorResponse) {
      const problem = error.error as { detail?: string; errors?: Record<string, string> } | null;
      if (problem?.errors) {
        return Object.entries(problem.errors).map(([field, message]) => `${field}: ${message}`).join(' · ');
      }
      return problem?.detail ?? `Error ${error.status}`;
    }
    return 'Error inesperado';
  }
}
