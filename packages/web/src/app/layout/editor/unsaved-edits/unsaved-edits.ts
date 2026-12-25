import {
  ChangeDetectionStrategy,
  Component,
  computed,
  inject,
  output,
  signal,
  viewChild,
} from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import { Button } from '../../../ui/button/button';
import { Dialog } from '../../../ui/dialog/dialog';
import { ResumeDrafts } from '../../resume-draft/resume-draft';
import { openProblems } from '../../resume-saving/resume-problems';
import { ResumeSaving } from '../../resume-saving/resume-saving';
import { SaveProblemLine } from '../save-problem/save-problem';

interface PendingAction {
  readonly slug: string;
  readonly openNext: string | null;
}

@Component({
  selector: 'mr-unsaved-edits',
  imports: [Button, Dialog, SaveProblemLine, TranslocoPipe],
  templateUrl: './unsaved-edits.html',
  styleUrl: './unsaved-edits.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class UnsavedEdits {
  readonly leave = output<string>();
  readonly exportSaved = output<{ readonly slug: string; readonly revision: number }>();
  readonly resolveConflict = output();

  protected readonly resumeDrafts = inject(ResumeDrafts);
  protected readonly resumeSaving = inject(ResumeSaving);
  protected readonly pending = signal<PendingAction | null>(null);
  protected readonly problem = computed(() => {
    const slug = this.pending()?.slug;
    const draft = slug === undefined ? undefined : this.resumeDrafts.draft(slug);
    const problem = slug === undefined ? undefined : this.resumeSaving.state(slug).problem;
    if (!draft || problem?.kind !== 'invalid' || problem.message || problem.fields.length === 0) {
      return problem;
    }
    return openProblems(draft, problem.fields).length > 0 ? problem : undefined;
  });
  private readonly dialog = viewChild.required(Dialog);

  askToLeave(slug: string, openNext: string): void {
    this.ask({ slug, openNext });
  }

  askToExport(slug: string): void {
    this.ask({ slug, openNext: null });
  }

  protected discard({ slug, openNext }: PendingAction): void {
    this.resumeSaving.discard(slug);
    this.leaveFor(openNext!);
  }

  protected keep(pending: PendingAction): void {
    this.dialog().close();
    if (pending.openNext === null && this.resumeSaving.conflictingRevision(pending.slug) !== null) {
      this.resolveConflict.emit();
    }
  }

  protected async save(pending: PendingAction): Promise<void> {
    const saved = await this.resumeSaving.save(pending.slug);
    if (saved === null || !this.dialog().isOpen() || this.pending() !== pending) {
      return;
    }
    if (pending.openNext === null) {
      this.exportRevision(pending.slug, saved);
    } else {
      this.leaveFor(pending.openNext);
    }
  }

  protected exportRevision(slug: string, revision: number): void {
    this.dialog().close();
    this.exportSaved.emit({ slug, revision });
  }

  private leaveFor(openNext: string): void {
    this.dialog().close();
    this.leave.emit(openNext);
  }

  private ask(pending: PendingAction): void {
    this.pending.set(pending);
    this.dialog().open();
  }
}
