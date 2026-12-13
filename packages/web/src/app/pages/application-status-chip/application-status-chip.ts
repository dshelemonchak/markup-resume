import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import type { ApplicationStatus } from '../application';

/**
 * t(applications.status.saved, applications.status.applied, applications.status.interview,
 * applications.status.offer, applications.status.rejected, applications.status.noReply)
 */

/** The chip of an application's status (DESIGN.md, Application status chips). */
@Component({
  selector: 'mr-application-status-chip',
  imports: [TranslocoPipe],
  templateUrl: './application-status-chip.html',
  styleUrl: './application-status-chip.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ApplicationStatusChip {
  readonly status = input.required<ApplicationStatus>();
}
