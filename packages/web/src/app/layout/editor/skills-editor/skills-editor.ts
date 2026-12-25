import { ChangeDetectionStrategy, Component, model, inject } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import { Button } from '../../../ui/button/button';
import { ChipInput } from '../../../ui/form/chip-input/chip-input';
import { FormItem } from '../../../ui/form/form-item/form-item';
import { RemovedRow } from '../../../ui/form/removed-row/removed-row';
import type { SkillGroup } from '../../resume-content/resume-content';
import type { Drafted } from '../../resume-draft/resume-draft-content';
import { injectItemList } from '../item-list';
import { ResumeFieldErrors } from '../../resume-saving/resume-field-errors';
import {
  type DraftList,
  insertItem,
  removeItem,
  replaceItemValue,
} from '../../resume-draft/resume-draft-list';

@Component({
  selector: 'mr-skills-editor',
  imports: [Button, ChipInput, FormItem, RemovedRow, TranslocoPipe],
  templateUrl: './skills-editor.html',
  styleUrl: './skills-editor.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SkillsEditor {
  readonly groups = model.required<DraftList<Drafted<SkillGroup>>>();

  protected readonly list = injectItemList(this.groups);
  protected readonly errors = inject(ResumeFieldErrors);

  protected kept(skills: DraftList<string>): DraftList<string> {
    return skills.filter((skill) => !skill.removed);
  }

  protected addSkill(key: string, skills: DraftList<string>): void {
    const added = insertItem(skills, '');
    this.list.change(key, { skills: added });
    this.list.focus(added.at(-1)!.key, 'input');
  }

  protected typeSkill(key: string, skills: DraftList<string>, skill: string, value: string): void {
    this.list.change(key, { skills: replaceItemValue(skills, skill, value) });
  }

  protected removeSkill(key: string, skills: DraftList<string>, skill: string): void {
    const kept = skills.filter((item) => !item.removed);
    const index = kept.findIndex((item) => item.key === skill);
    const neighbour = kept[index + 1] ?? kept[index - 1];
    this.list.change(key, { skills: removeItem(skills, skill) });
    this.list.focus(neighbour?.key ?? key, neighbour ? 'input' : '.add-skill button');
  }
}
