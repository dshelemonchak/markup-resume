import { ChangeDetectionStrategy, Component, model, inject } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import { Button } from '../../../ui/button/button';
import { DateRange } from '../../../ui/form/date-range/date-range';
import { FormItem } from '../../../ui/form/form-item/form-item';
import { RemovedRow } from '../../../ui/form/removed-row/removed-row';
import { injectItemList } from '../../../ui/form/item-list';
import { ResumeFieldErrors } from '../../resume-saving/resume-field-errors';
import type { Degree } from '../../resume-content/resume-content';
import type { Drafted } from '../../resume-draft/resume-draft-content';
import type { DraftList } from '../../../ui/form/draft-list';

@Component({
  selector: 'mr-degrees-editor',
  imports: [Button, DateRange, FormItem, RemovedRow, TranslocoPipe],
  templateUrl: './degrees-editor.html',
  styleUrl: './degrees-editor.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DegreesEditor {
  readonly degrees = model.required<DraftList<Drafted<Degree>>>();

  protected readonly list = injectItemList(this.degrees);
  protected readonly errors = inject(ResumeFieldErrors);
}
