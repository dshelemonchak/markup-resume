import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  ElementRef,
  Injector,
  afterNextRender,
  computed,
  effect,
  inject,
  input,
  untracked,
} from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import { ResumeApi } from '../../../api/resume-api';
import { Button } from '../../../ui/button/button';
import { FormSection } from '../../../ui/form/form-section/form-section';
import { SelectField } from '../../../ui/form/select-field/select-field';
import { StringList } from '../../../ui/form/string-list/string-list';
import { TextField } from '../../../ui/form/text-field/text-field';
import { ConflictNotice } from '../conflict-notice/conflict-notice';
import { ContactsEditor } from '../contacts-editor/contacts-editor';
import { EducationEditor } from '../education-editor/education-editor';
import { EmployersEditor } from '../employers-editor/employers-editor';
import { ResumeDrafts } from '../../resume-draft/resume-draft';
import type { Drafted, ResumeDraft } from '../../resume-draft/resume-draft-content';
import type { Employer, School, Section } from '../../resume-content/resume-content';
import { replaceItemValue } from '../../../ui/form/draft-list';
import { ResumeFieldErrors } from '../../resume-saving/resume-field-errors';
import type { FieldProblem } from '../../resume-saving/resume-problems';
import { ResumeSaving } from '../../resume-saving/resume-saving';
import { SaveProblemLine } from '../save-problem/save-problem';
import { SkillsEditor } from '../skills-editor/skills-editor';

@Component({
  selector: 'mr-resume-editor',
  imports: [
    Button,
    ConflictNotice,
    ContactsEditor,
    EducationEditor,
    EmployersEditor,
    FormSection,
    SaveProblemLine,
    SelectField,
    SkillsEditor,
    StringList,
    TextField,
    TranslocoPipe,
  ],
  providers: [ResumeFieldErrors],
  templateUrl: './resume-editor.html',
  styleUrl: './resume-editor.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ResumeEditor {
  readonly slug = input.required<string>();

  private readonly api = inject(ResumeApi);
  private readonly resumeDrafts = inject(ResumeDrafts);
  private readonly resumeSaving = inject(ResumeSaving);
  protected readonly fieldErrors = inject(ResumeFieldErrors);
  private readonly injector = inject(Injector);
  private readonly destroyRef = inject(DestroyRef);
  private readonly element = inject<ElementRef<HTMLElement>>(ElementRef);

  protected readonly content = this.api.resumeContent(() => this.slug());
  protected readonly templates = this.api.templates();

  protected readonly draft = computed(() => this.resumeDrafts.draft(this.slug()));
  protected readonly dirty = computed(() => this.resumeDrafts.dirty(this.slug()));
  protected readonly undoable = computed(() => this.resumeDrafts.canUndoDiscard(this.slug()));
  protected readonly saveState = computed(() => this.resumeSaving.state(this.slug()));
  protected readonly revisions = computed(() => this.resumeDrafts.revisions(this.slug()));
  protected readonly conflict = computed(() => this.resumeSaving.conflictingRevision(this.slug()));
  protected readonly nextRevision = computed(
    () => Math.max(this.revisions()?.seen ?? 0, this.conflict() ?? 0) + 1,
  );
  protected readonly conflictAuthor = computed(() => {
    const revision = this.conflict();
    const rejected = this.saveState().conflict;
    if (rejected && rejected.revision === revision) {
      return rejected.author;
    }
    const loaded = this.content.hasValue() ? this.content.value() : undefined;
    return loaded && loaded.revision === revision ? loaded.author : null;
  });

  protected readonly templateOptions = computed(() => {
    const draft = this.draft();
    if (!draft) {
      return [];
    }
    const names = this.templates.hasValue() ? this.templates.value().map(({ name }) => name) : [];
    const choices = names.includes(draft.template) ? names : [draft.template, ...names];
    return choices.map((name) => ({ value: name, label: name }));
  });

  constructor() {
    effect(() => {
      this.dirty();
      if (!this.resumeSaving.state(this.slug()).saving) {
        this.openLoaded();
      }
    });
    effect(() => this.fieldErrors.slug.set(this.slug()));
  }

  protected edit(change: Partial<ResumeDraft>): void {
    const draft = this.draft();
    if (draft) {
      this.resumeDrafts.set(this.slug(), { ...draft, ...change });
    }
  }

  protected editSection(key: string, section: Drafted<Section>): void {
    const draft = this.draft();
    if (draft) {
      this.edit({ sections: replaceItemValue(draft.sections, key, section) });
    }
  }

  protected kept(items: readonly { readonly removed: boolean }[]): number {
    return items.filter((item) => !item.removed).length;
  }

  protected keptDegrees(schools: Drafted<readonly School[]>): number {
    return schools
      .filter((school) => !school.removed)
      .reduce((total, school) => total + this.kept(school.value.degrees), 0);
  }

  protected keptProjects(employers: Drafted<readonly Employer[]>): number {
    return employers
      .filter((employer) => !employer.removed)
      .reduce((total, employer) => total + this.kept(employer.value.projects), 0);
  }

  protected discard(): void {
    this.resumeSaving.discard(this.slug());
    this.openLoaded();
    this.focusAfterRender('.undo button');
  }

  protected undo(): void {
    this.resumeDrafts.undoDiscard(this.slug());
    this.focusAfterRender('.discard button');
  }

  protected async save(): Promise<void> {
    const slug = this.slug();
    await this.resumeSaving.save(slug);
    if (this.destroyRef.destroyed || slug !== this.slug()) {
      return;
    }
    const [first] = this.fieldErrors.open();
    if (first && !this.focusedElsewhere()) {
      this.reveal(first);
    } else {
      this.focusAfterRender('.conflict button', '.save button:not(:disabled)', '.status');
    }
  }

  protected reload(revision: number): void {
    this.discard();
    if (!this.content.hasValue() || this.content.value().revision < revision) {
      this.content.reload();
    }
  }

  protected keepEditing(revision: number): void {
    this.resumeDrafts.see(this.slug(), revision);
    this.focusAfterRender('.save button');
  }

  protected reveal(problem: FieldProblem): void {
    const host = this.element.nativeElement;
    const within = (key: string, selector: string) =>
      host.querySelector<HTMLElement>(`[data-key="${key}"] ${selector}`);
    afterNextRender(
      () => {
        for (const key of problem.trail) {
          const toggle = within(key, '.toggle button');
          if (toggle?.getAttribute('aria-expanded') === 'false') {
            toggle.click();
          }
        }
        const target = problem.key || problem.section;
        afterNextRender(
          () => (within(target, '[aria-invalid="true"]') ?? within(target, 'button'))?.focus(),
          { injector: this.injector },
        );
      },
      { injector: this.injector },
    );
  }

  private focusedElsewhere(): boolean {
    const focused = document.activeElement;
    return !!focused && focused !== document.body && !this.element.nativeElement.contains(focused);
  }

  private openLoaded(): void {
    if (this.content.hasValue()) {
      const { content, revision } = this.content.value();
      const slug = this.slug();
      untracked(() => {
        if (this.resumeDrafts.open(slug, content, revision)) {
          this.resumeSaving.confirm(slug, revision);
        }
      });
    }
  }

  private focusAfterRender(...selectors: string[]): void {
    afterNextRender(
      () => {
        if (this.focusedElsewhere()) {
          return;
        }
        for (const selector of selectors) {
          const target = this.element.nativeElement.querySelector<HTMLElement>(selector);
          if (target) {
            target.focus();
            return;
          }
        }
      },
      { injector: this.injector },
    );
  }
}
