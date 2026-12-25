import { ChangeDetectionStrategy, Component, model, inject } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import { Button } from '../../../ui/button/button';
import { FormItem } from '../../../ui/form/form-item/form-item';
import { RemovedRow } from '../../../ui/form/removed-row/removed-row';
import { DegreesEditor } from '../degrees-editor/degrees-editor';
import { injectItemList } from '../../../ui/form/item-list';
import { ResumeFieldErrors } from '../../resume-saving/resume-field-errors';
import type { School } from '../../resume-content/resume-content';
import type { Drafted } from '../../resume-draft/resume-draft-content';
import type { DraftList } from '../../../ui/form/draft-list';

@Component({
  selector: 'mr-education-editor',
  imports: [Button, DegreesEditor, FormItem, RemovedRow, TranslocoPipe],
  templateUrl: './education-editor.html',
  styleUrl: './education-editor.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class EducationEditor {
  readonly schools = model.required<DraftList<Drafted<School>>>();

  protected readonly list = injectItemList(this.schools);
  protected readonly errors = inject(ResumeFieldErrors);
}
