import {
  ChangeDetectionStrategy,
  Component,
  type ElementRef,
  Injector,
  afterNextRender,
  computed,
  effect,
  inject,
  input,
  linkedSignal,
  output,
  signal,
  untracked,
  viewChild,
} from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import type { ResumeContentDto } from '../../../api/resume-api';
import { PHONE, WIDE_SCREEN, injectMediaQuery } from '../../../ui/breakpoints';
import { Dialog } from '../../../ui/dialog/dialog';
import { parseResumeContent } from '../../resume-content/parse-resume-content';
import { ResumeDrafts } from '../../resume-draft/resume-draft';
import { type ResumeDraft, toContent, toDraft } from '../../resume-draft/resume-draft-content';
import { ResumeSaving } from '../../resume-saving/resume-saving';
import { SaveBar } from '../save-bar/save-bar';

interface Entry {
  readonly draft: ResumeDraft | undefined;
  readonly text: string;
}

let nextId = 0;

@Component({
  selector: 'mr-json-editor',
  imports: [Dialog, SaveBar, TranslocoPipe],
  templateUrl: './json-editor.html',
  styleUrl: './json-editor.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class JsonEditor {
  readonly slug = input.required<string>();
  readonly conflictAuthor = input<ResumeContentDto['author'] | null>(null);
  readonly reload = output<number>();

  private readonly resumeDrafts = inject(ResumeDrafts);
  private readonly resumeSaving = inject(ResumeSaving);
  private readonly injector = inject(Injector);
  private readonly wide = injectMediaQuery(WIDE_SCREEN);
  private readonly phone = injectMediaQuery(PHONE);
  private readonly dialog = viewChild.required(Dialog);
  private readonly list = viewChild<ElementRef<HTMLElement>>('list');

  protected readonly id = `json-editor-${nextId++}`;
  protected readonly opened = signal(false);

  protected readonly entry = linkedSignal<ResumeDraft | undefined, Entry>({
    source: () => this.resumeDrafts.draft(this.slug()),
    computation: (draft, previous) => {
      if (previous && previous.value.draft === draft) {
        return previous.value;
      }
      return { draft, text: draft ? JSON.stringify(toContent(draft), null, 2) : '' };
    },
  });
  protected readonly problem = computed(() => {
    const { draft, text } = this.entry();
    const result = draft ? parseResumeContent(text) : undefined;
    return result && 'problem' in result ? result.problem : undefined;
  });
  protected readonly saving = computed(() => this.resumeSaving.state(this.slug()).saving === true);
  protected readonly rejected = computed(() => {
    const problem = this.resumeSaving.state(this.slug()).problem;
    const current = problem?.kind === 'invalid' && problem.sent === this.entry().draft;
    return current && !this.problem() ? problem.problems : [];
  });

  constructor() {
    effect(() => {
      this.wide();
      this.phone();
      untracked(() => {
        if (this.dialog().isOpen()) {
          this.dialog().close();
        }
      });
    });
  }

  open(): void {
    this.opened.set(true);
    this.dialog().open();
  }

  protected type(text: string): void {
    const result = parseResumeContent(text);
    if ('problem' in result) {
      this.entry.set({ draft: this.entry().draft, text });
      return;
    }
    const draft = toDraft(result.content);
    this.entry.set({ draft, text });
    this.resumeDrafts.set(this.slug(), draft);
  }

  protected focusProblems(): void {
    afterNextRender(() => this.list()?.nativeElement.focus(), { injector: this.injector });
  }
}
