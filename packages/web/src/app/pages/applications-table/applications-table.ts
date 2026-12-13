import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import type { Application } from '../application';
import { ApplicationRow } from '../application-row/application-row';

/** The tracker table for a tablet and wider; a click anywhere on a row opens that application. */
@Component({
  selector: 'mr-applications-table',
  imports: [ApplicationRow, TranslocoPipe],
  templateUrl: './applications-table.html',
  styleUrl: './applications-table.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ApplicationsTable {
  readonly applications = input.required<readonly Application[]>();
  readonly selectedId = input<string | null>(null);
  readonly openApplication = output<Application>();
}
