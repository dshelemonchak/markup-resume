import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import { Button } from '../../ui/button/button';
import { RevisionTag } from '../../ui/revision-tag/revision-tag';
import type { Application } from '../application';
import { ApplicationStatusChip } from '../application-status-chip/application-status-chip';

/**
 * One application in the tracker table. The whole row is clickable; the button in its first cell gives
 * the same action to the keyboard and screen readers, and its click reaches the row.
 * Up to the tablet width the position moves under the company and the Letter column goes.
 */
@Component({
  selector: 'tr[mr-application-row]',
  imports: [ApplicationStatusChip, Button, DatePipe, RevisionTag, TranslocoPipe],
  templateUrl: './application-row.html',
  styleUrl: './application-row.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ApplicationRow {
  readonly application = input.required<Application>();
  /** The application shown in the details beside the table. */
  readonly selected = input(false);
}
