import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  ElementRef,
  Injector,
  afterNextRender,
  computed,
  inject,
  input,
  output,
} from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import type { ResumeContentDto } from '../../../api/resume-api';
import { Button } from '../../../ui/button/button';
import { ResumeDrafts } from '../../resume-draft/resume-draft';
import { ResumeFieldErrors } from '../../resume-saving/resume-field-errors';
import type { FieldProblem } from '../../resume-saving/resume-problems';
import { ResumeSaving } from '../../resume-saving/resume-saving';
import { ConflictNotice } from '../conflict-notice/conflict-notice';
import { SaveProblemLine } from '../save-problem/save-problem';

@Component({
  selector: 'mr-save-bar',
  imports: [Button, ConflictNotice, SaveProblemLine, TranslocoPipe],
  templateUrl: './save-bar.html',
  styleUrl: './save-bar.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SaveBar {
  readonly slug = input.required<string>();
  readonly conflictAuthor = input<ResumeContentDto['author'] | null>(null);
  readonly blocked = input(false);
  readonly reload = output<number>();
  readonly attention = output<FieldProblem>();

  private readonly resumeDrafts = inject(ResumeDrafts);
  private readonly resumeSaving = inject(ResumeSaving);
  protected readonly fieldErrors = inject(ResumeFieldErrors);
  private readonly injector = inject(Injector);
  private readonly destroyRef = inject(DestroyRef);
  private readonly element = inject<ElementRef<HTMLElement>>(ElementRef);

  protected readonly dirty = computed(() => this.resumeDrafts.dirty(this.slug()));
  protected readonly undoable = computed(() => this.resumeDrafts.canUndoDiscard(this.slug()));
  protected readonly saveState = computed(() => this.resumeSaving.state(this.slug()));
  protected readonly revisions = computed(() => this.resumeDrafts.revisions(this.slug()));
  protected readonly conflict = computed(() => this.resumeSaving.conflictingRevision(this.slug()));
  protected readonly nextRevision = computed(
    () => Math.max(this.revisions()?.seen ?? 0, this.conflict() ?? 0) + 1,
  );

  protected discard(): void {
    this.resumeSaving.discard(this.slug());
    this.focusAfterRender('.undo button', '.status');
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
      this.attention.emit(first);
    } else {
      this.focusAfterRender('.conflict button', '.save button:not(:disabled)', '.status');
    }
  }

  protected discardThenReload(revision: number): void {
    this.discard();
    this.reload.emit(revision);
  }

  protected keepEditing(revision: number): void {
    this.resumeDrafts.see(this.slug(), revision);
    this.focusAfterRender('.save button');
  }

  private focusedElsewhere(): boolean {
    const focused = document.activeElement;
    const editor = this.element.nativeElement.parentElement;
    return !!focused && focused !== document.body && !editor?.contains(focused);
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
