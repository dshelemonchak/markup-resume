import { ChangeDetectionStrategy, Component, input, linkedSignal, model, inject } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import { Button } from '../../../ui/button/button';
import { DateRange } from '../../../ui/form/date-range/date-range';
import { FormItem } from '../../../ui/form/form-item/form-item';
import { RemovedRow } from '../../../ui/form/removed-row/removed-row';
import { shownDateRange } from '../../../ui/form/resume-date';
import { injectItemList } from '../../../ui/form/item-list';
import { ResumeFieldErrors } from '../../resume-saving/resume-field-errors';
import { ProjectsEditor } from '../projects-editor/projects-editor';
import type { Employer, Experience, Projects } from '../../resume-content/resume-content';
import type { Drafted } from '../../resume-draft/resume-draft-content';
import type { DraftList } from '../../../ui/form/draft-list';

@Component({
  selector: 'mr-employers-editor',
  imports: [Button, DateRange, FormItem, ProjectsEditor, RemovedRow, TranslocoPipe],
  templateUrl: './employers-editor.html',
  styleUrl: './employers-editor.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class EmployersEditor {
  readonly employers = model.required<DraftList<Drafted<Employer>>>();
  readonly sectionType = input.required<Experience['type'] | Projects['type']>();

  protected readonly list = injectItemList(this.employers);
  protected readonly errors = inject(ResumeFieldErrors);
  protected readonly range = shownDateRange;

  protected readonly openItems = linkedSignal<DraftList<Drafted<Employer>>, ReadonlyMap<string, boolean>>({
    source: this.employers,
    computation: (employers, previous) => {
      const open = new Map(previous?.value);
      const lists = [employers, ...employers.map((employer) => employer.value.projects)];
      const fresh = !lists.flat().some((item) => open.has(item.key));
      for (const items of lists) {
        items.forEach((item, index) => {
          if (!open.has(item.key)) {
            open.set(item.key, !fresh || index === 0);
          }
        });
      }
      return open;
    },
  });

  protected toggle(key: string): void {
    this.openItems.update((open) => new Map(open).set(key, !open.get(key)));
  }

  protected kept(items: readonly { readonly removed: boolean }[]): number {
    return items.filter((item) => !item.removed).length;
  }

  protected changeDates(
    key: string,
    employer: Drafted<Employer>,
    change: Partial<Pick<Employer, 'fromDate' | 'toDate'>>,
  ): void {
    if (this.sectionType() === 'experience') {
      this.list.change(key, change);
      return;
    }
    const projects = employer.projects.map((project) => ({
      ...project,
      value: { ...project.value, ...change },
    }));
    this.list.change(key, { ...change, projects });
  }
}
