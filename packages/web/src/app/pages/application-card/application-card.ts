import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import { Button } from '../../ui/button/button';
import { RevisionTag } from '../../ui/revision-tag/revision-tag';
import type { Application } from '../application';
import { ApplicationStatusChip } from '../application-status-chip/application-status-chip';

/** One application in the list on a phone; the whole card is a button that opens its details. */
@Component({
  selector: 'mr-application-card',
  imports: [ApplicationStatusChip, Button, DatePipe, RevisionTag, TranslocoPipe],
  templateUrl: './application-card.html',
  styleUrl: './application-card.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ApplicationCard {
  readonly application = input.required<Application>();
}
