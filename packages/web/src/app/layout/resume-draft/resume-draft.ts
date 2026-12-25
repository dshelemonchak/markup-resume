import { DOCUMENT, Injectable, computed, effect, inject, signal } from '@angular/core';
import type { ResumeContent } from '../resume-content/resume-content';
import { type ResumeDraft, toContent, toDraft } from './resume-draft-content';

interface OpenedResume {
  readonly base: ResumeContent;
  readonly draft: ResumeDraft;
  readonly basedOn: number;
  readonly seen: number;
  readonly discarded?: OpenedResume | undefined;
  readonly sent?: ResumeContent | undefined;
}

@Injectable({ providedIn: 'root' })
export class ResumeDrafts {
  private readonly opened = signal<ReadonlyMap<string, OpenedResume>>(new Map());

  readonly anyDirty = computed(() => [...this.opened().keys()].some((slug) => this.dirty(slug)));

  constructor() {
    const window = inject(DOCUMENT).defaultView!;
    const warn = (event: Event) => event.preventDefault();
    effect((onCleanup) => {
      if (this.anyDirty()) {
        window.addEventListener('beforeunload', warn);
        onCleanup(() => window.removeEventListener('beforeunload', warn));
      }
    });
  }

  open(slug: string, base: ResumeContent, revision: number): boolean {
    const resume = this.opened().get(slug);
    if (resume && revision <= resume.basedOn) {
      return false;
    }
    if (!resume || !this.dirty(slug)) {
      const discarded = resume?.discarded;
      this.store(slug, { base, draft: toDraft(base), basedOn: revision, seen: revision, discarded });
      return false;
    }
    if (!resume.sent || comparable(base) !== comparable(resume.sent)) {
      return false;
    }
    this.store(slug, { ...resume, base, basedOn: revision, seen: revision, sent: undefined });
    return true;
  }

  sending(slug: string, sent: ResumeContent): void {
    const resume = this.opened().get(slug);
    if (resume) {
      this.store(slug, { ...resume, sent });
    }
  }

  clear(): void {
    this.opened.set(new Map());
  }

  revisions(slug: string): { readonly basedOn: number; readonly seen: number } | undefined {
    const resume = this.opened().get(slug);
    return resume && { basedOn: resume.basedOn, seen: resume.seen };
  }

  see(slug: string, revision: number): void {
    const resume = this.opened().get(slug);
    if (resume) {
      this.store(slug, { ...resume, seen: revision });
    }
  }

  saved(slug: string, sent: ResumeContent, revision: number): void {
    const resume = this.opened().get(slug);
    if (resume) {
      const draft = this.dirty(slug) ? resume.draft : toDraft(sent);
      this.store(slug, { base: sent, draft, basedOn: revision, seen: revision });
    }
  }

  draft(slug: string): ResumeDraft | undefined {
    return this.opened().get(slug)?.draft;
  }

  set(slug: string, draft: ResumeDraft): void {
    const resume = this.opened().get(slug);
    if (resume) {
      this.store(slug, { ...resume, draft, discarded: undefined });
    }
  }

  discard(slug: string): void {
    const resume = this.opened().get(slug);
    if (resume) {
      const discarded = { ...resume, discarded: undefined };
      this.store(slug, { ...resume, draft: toDraft(resume.base), discarded });
    }
  }

  canUndoDiscard(slug: string): boolean {
    return this.opened().get(slug)?.discarded !== undefined;
  }

  undoDiscard(slug: string): void {
    const discarded = this.opened().get(slug)?.discarded;
    if (discarded) {
      this.store(slug, discarded);
    }
  }

  dirty(slug: string): boolean {
    const resume = this.opened().get(slug);
    if (!resume) {
      return false;
    }
    return comparable(toContent(resume.draft)) !== comparable(resume.base);
  }

  private store(slug: string, resume: OpenedResume): void {
    this.opened.update((opened) => new Map(opened).set(slug, resume));
  }
}

function comparable(content: ResumeContent): string {
  return JSON.stringify(toContent(toDraft(content)), (_, value: unknown) =>
    typeof value === 'object' && value !== null && !Array.isArray(value)
      ? Object.fromEntries(Object.entries(value).sort(([a], [b]) => a.localeCompare(b)))
      : value,
  );
}
