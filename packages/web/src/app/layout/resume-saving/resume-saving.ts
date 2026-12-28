import { HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { ResumeApi, type ResumeContentDto, type ResumeProblemDto } from '../../api/resume-api';
import { ResumeDrafts } from '../resume-draft/resume-draft';
import { type ResumeDraft, toContent } from '../resume-draft/resume-draft-content';
import { type ResolvedProblems, resolveProblems } from './resume-problems';

export type SaveProblem =
  | { readonly kind: 'unreachable' | 'tooLarge' | 'storageFull' | 'unknownRevision' | 'other' }
  | { readonly kind: 'rateLimited'; readonly seconds: number }
  | { readonly kind: 'tooManyRevisions'; readonly limit: number }
  | ({
      readonly kind: 'invalid';
      readonly problems: readonly ResumeProblemDto[];
      readonly sent: ResumeDraft;
    } & ResolvedProblems);

export interface SaveState {
  readonly saving?: boolean;
  readonly savedAs?: number;
  readonly problem?: SaveProblem | undefined;
  readonly conflict?: { readonly revision: number; readonly author: ResumeContentDto['author'] };
}

interface ErrorBody {
  readonly error?: string;
  readonly revision?: number;
  readonly author?: ResumeContentDto['author'];
  readonly limit?: number;
  readonly problems?: readonly ResumeProblemDto[];
}

const RETRY_SECONDS = 60;

@Injectable({ providedIn: 'root' })
export class ResumeSaving {
  private readonly api = inject(ResumeApi);
  private readonly resumeDrafts = inject(ResumeDrafts);
  private readonly states = signal<ReadonlyMap<string, SaveState>>(new Map());

  state(slug: string): SaveState {
    return this.states().get(slug) ?? {};
  }

  conflictingRevision(slug: string): number | null {
    const seen = this.resumeDrafts.revisions(slug)?.seen;
    const { saving, conflict } = this.state(slug);
    if (seen === undefined || saving || !this.resumeDrafts.dirty(slug)) {
      return null;
    }
    const listed = this.api.resumes.hasValue()
      ? this.api.resumes.value().find((resume) => resume.slug === slug)?.revision
      : undefined;
    const newest = Math.max(listed ?? 0, conflict?.revision ?? 0);
    return newest > seen ? newest : null;
  }

  discard(slug: string): void {
    this.resumeDrafts.discard(slug);
    this.put(slug, { ...this.state(slug), problem: undefined });
  }

  clear(): void {
    this.resumeDrafts.clear();
    this.states.set(new Map());
  }

  confirm(slug: string, revision: number): void {
    if (!this.state(slug).saving) {
      this.put(slug, { savedAs: revision });
    }
  }

  async save(slug: string): Promise<number | null> {
    const draft = this.resumeDrafts.draft(slug);
    const revisions = this.resumeDrafts.revisions(slug);
    if (!draft || !revisions || this.state(slug).saving || this.conflictingRevision(slug) !== null) {
      return null;
    }
    if (!this.resumeDrafts.dirty(slug)) {
      return revisions.basedOn;
    }
    const content = toContent(draft);
    this.put(slug, { saving: true });
    this.resumeDrafts.sending(slug, content);
    try {
      const { revision, saved } = await this.api.saveRevision(
        slug,
        revisions.basedOn,
        revisions.seen,
        content,
      );
      this.resumeDrafts.saved(slug, content, revision);
      this.put(slug, saved ? { savedAs: revision } : {});
      return revision;
    } catch (error) {
      const failed = failedState(error, draft);
      const landed = failed.problem?.kind === 'unreachable' ? await this.recognizeLanded(slug) : null;
      if (landed !== null) {
        this.put(slug, { savedAs: landed });
      } else {
        this.put(slug, this.resumeDrafts.dirty(slug) ? failed : {});
      }
      return landed;
    }
  }

  private async recognizeLanded(slug: string): Promise<number | null> {
    try {
      const { content, revision } = await this.api.readContent(slug);
      const landed = this.resumeDrafts.draft(slug) && this.resumeDrafts.open(slug, content, revision);
      return landed ? revision : null;
    } catch {
      return null;
    }
  }

  private put(slug: string, state: SaveState): void {
    if (this.resumeDrafts.draft(slug)) {
      this.states.update((states) => new Map(states).set(slug, state));
    }
  }
}

function failedState(error: unknown, sent: ResumeDraft): SaveState {
  if (!(error instanceof HttpErrorResponse) || error.status === 0) {
    return { problem: { kind: 'unreachable' } };
  }
  if (error.status === 401) {
    return {};
  }
  const body = (error.error ?? {}) as ErrorBody;
  if (body.error === 'revision-conflict') {
    return { conflict: { revision: body.revision!, author: body.author! } };
  }
  return { problem: saveProblem(error, body, sent) };
}

function saveProblem(error: HttpErrorResponse, body: ErrorBody, sent: ResumeDraft): SaveProblem {
  if (error.status === 413) {
    return { kind: 'tooLarge' };
  }
  if (error.status === 429) {
    return { kind: 'rateLimited', seconds: Number(error.headers.get('Retry-After')) || RETRY_SECONDS };
  }
  if (error.status >= 500) {
    return { kind: 'unreachable' };
  }
  switch (body.error) {
    case 'too-many-revisions':
      return { kind: 'tooManyRevisions', limit: body.limit! };
    case 'storage-full':
      return { kind: 'storageFull' };
    case 'unknown-revision':
      return { kind: 'unknownRevision' };
    case 'invalid-content': {
      const problems = body.problems ?? [];
      return { kind: 'invalid', ...resolveProblems(sent, problems), problems, sent };
    }
    default:
      return { kind: 'other' };
  }
}
