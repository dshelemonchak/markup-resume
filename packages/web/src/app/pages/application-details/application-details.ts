import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import { Button } from '../../ui/button/button';
import { DummyMark } from '../../ui/dummy-mark/dummy-mark';
import { APPLICATION_STATUSES, type Application } from '../application';
import { ApplicationStatusChip } from '../application-status-chip/application-status-chip';

/** t(applications.details.stack) t(applications.details.salary) t(applications.details.employment) t(applications.details.nextStep) t(applications.details.comment) */

let nextId = 0;

/**
 * One application: its vacancy, status, the CV revision sent and the cover letter.
 * Shown beside the list on a wide screen and in a dialog on narrower ones, so both can be on the page at once:
 * each instance gets its own element ids. Every control that would save something waits for the API.
 */
@Component({
  selector: 'mr-application-details',
  imports: [ApplicationStatusChip, Button, DummyMark, TranslocoPipe],
  templateUrl: './application-details.html',
  styleUrl: './application-details.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ApplicationDetails {
  readonly application = input.required<Application>();
  /** Shows a close button, for the dialog. */
  readonly closable = input(false);
  readonly closeDetails = output();

  protected readonly id = `application-details-${nextId++}`;
  protected readonly statuses = APPLICATION_STATUSES;
  protected readonly notes = computed(() => {
    const { stack, salaryText, employmentNote, nextStep, comment } = this.application();
    return [
      { key: 'stack', text: stack },
      { key: 'salary', text: salaryText },
      { key: 'employment', text: employmentNote },
      { key: 'nextStep', text: nextStep },
      { key: 'comment', text: comment },
    ].filter((note) => note.text);
  });
}
