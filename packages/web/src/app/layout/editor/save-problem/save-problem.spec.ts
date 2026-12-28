import { TestBed } from '@angular/core/testing';
import { RESUME_CONTENT_FIXTURE } from '../../resume-content/resume-content.fixture';
import { toDraft } from '../../resume-draft/resume-draft-content';
import type { SaveProblem } from '../../resume-saving/resume-saving';
import { SaveProblemLine } from './save-problem';

const REJECTED = {
  kind: 'invalid',
  fields: [],
  problems: [],
  sent: toDraft(RESUME_CONTENT_FIXTURE),
} as const;

describe('SaveProblemLine', () => {
  const problems: readonly [SaveProblem, string][] = [
    [{ kind: 'unreachable' }, 'Try “Save as @10” again.'],
    [{ kind: 'rateLimited', seconds: 30 }, 'in 30 s'],
    [{ kind: 'tooManyRevisions', limit: 100 }, 'limit of 100 revisions'],
    [{ kind: 'storageFull' }, 'storage is full'],
    [{ kind: 'tooLarge' }, 'too large'],
    [{ kind: 'unknownRevision' }, 'no longer exists'],
    [{ ...REJECTED, message: null }, 'rejected some fields'],
    [{ ...REJECTED, message: 'Unknown field.' }, 'Unknown field.'],
    [{ kind: 'other' }, 'Could not save.'],
  ];

  it.each(problems)('says what went wrong for %o', async (problem, text) => {
    const fixture = TestBed.createComponent(SaveProblemLine);
    fixture.componentRef.setInput('problem', problem);
    fixture.componentRef.setInput('revision', 10);
    await fixture.whenStable();
    expect((fixture.nativeElement as HTMLElement).querySelector('[role="alert"]')!.textContent).toContain(
      text,
    );
  });
});
