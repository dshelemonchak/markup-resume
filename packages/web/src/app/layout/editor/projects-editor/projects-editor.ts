import { ChangeDetectionStrategy, Component, input, model, output, inject } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import { Button } from '../../../ui/button/button';
import { DateRange } from '../../../ui/form/date-range/date-range';
import { FormItem } from '../../../ui/form/form-item/form-item';
import { RemovedRow } from '../../../ui/form/removed-row/removed-row';
import { shownDateRange } from '../../../ui/form/resume-date';
import { StringList } from '../../../ui/form/string-list/string-list';
import { TextField } from '../../../ui/form/text-field/text-field';
import { injectItemList } from '../../../ui/form/item-list';
import { ResumeFieldErrors } from '../../resume-saving/resume-field-errors';
import type { Employer, Experience, Project, Projects } from '../../resume-content/resume-content';
import type { Drafted } from '../../resume-draft/resume-draft-content';
import type { DraftList } from '../../../ui/form/draft-list';

@Component({
  selector: 'mr-projects-editor',
  imports: [Button, DateRange, FormItem, RemovedRow, StringList, TextField, TranslocoPipe],
  templateUrl: './projects-editor.html',
  styleUrl: './projects-editor.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ProjectsEditor {
  readonly projects = model.required<DraftList<Drafted<Project>>>();
  readonly employer = input.required<Pick<Employer, 'fromDate' | 'toDate'>>();
  readonly sectionType = input.required<Experience['type'] | Projects['type']>();
  readonly openItems = input<ReadonlyMap<string, boolean>>(new Map());
  readonly toggled = output<string>();

  protected readonly list = injectItemList(this.projects);
  protected readonly errors = inject(ResumeFieldErrors);
  protected readonly range = shownDateRange;

  protected kept(items: readonly { readonly removed: boolean }[]): number {
    return items.filter((item) => !item.removed).length;
  }

  protected add(): void {
    const { fromDate, toDate } =
      this.sectionType() === 'projects' ? this.employer() : { fromDate: '', toDate: null };
    this.list.add({ fromDate, toDate, role: '', domain: null, achievements: [], stack: null });
  }
}
