import { HttpErrorResponse } from '@angular/common/http';
import { type Signal, computed, inject } from '@angular/core';
import { toObservable, toSignal } from '@angular/core/rxjs-interop';
import { type Observable, catchError, concat, map, of, scan, switchMap, timer } from 'rxjs';
import { ResumeApi } from '../../api/resume-api';
import type { PreviewMode } from '../preview-mode';
import { ResumeDrafts } from '../resume-draft/resume-draft';
import { toContent } from '../resume-draft/resume-draft-content';

const DEBOUNCE_MS = 500;
const DEFAULT_RETRY_SECONDS = 60;

export interface DraftPreview {
  readonly html: string | null;
  readonly failed: boolean;
  readonly basedOn: number;
}

export function injectDraftPreview(
  slug: Signal<string | null>,
  mode: Signal<PreviewMode>,
): Signal<DraftPreview | null> {
  const api = inject(ResumeApi);
  const drafts = inject(ResumeDrafts);

  const wanted = computed(
    () => {
      const selected = slug();
      if (!selected || !drafts.dirty(selected)) {
        return null;
      }
      return {
        slug: selected,
        mode: mode(),
        json: JSON.stringify(toContent(drafts.draft(selected)!)),
        basedOn: drafts.revisions(selected)!.basedOn,
      };
    },
    {
      equal: (a, b) =>
        a?.slug === b?.slug && a?.mode === b?.mode && a?.json === b?.json && a?.basedOn === b?.basedOn,
    },
  );

  function render(json: string, previewMode: PreviewMode): Observable<string | null> {
    return api.renderResume(json, previewMode).pipe(
      catchError((error: unknown) => {
        const failed = of(null);
        if (!(error instanceof HttpErrorResponse) || (error.status !== 429 && error.status !== 503)) {
          return failed;
        }
        const seconds = Number(error.headers.get('Retry-After')) || DEFAULT_RETRY_SECONDS;
        return concat(failed, timer(seconds * 1000).pipe(switchMap(() => render(json, previewMode))));
      }),
    );
  }

  const preview = toObservable(wanted).pipe(
    switchMap((request) =>
      request
        ? timer(DEBOUNCE_MS).pipe(
            switchMap(() => render(request.json, request.mode)),
            map((html) => ({ ...request, html })),
          )
        : of(null),
    ),
    scan(
      (last: (DraftPreview & { slug: string }) | null, answer) =>
        answer && {
          slug: answer.slug,
          basedOn: answer.basedOn,
          html: answer.html ?? (last?.slug === answer.slug ? last.html : null),
          failed: answer.html === null,
        },
      null,
    ),
  );
  const rendered = toSignal(preview, { initialValue: null });

  return computed(() => {
    const last = rendered();
    return wanted() && last?.slug === slug() ? last : null;
  });
}
