import { TestBed } from '@angular/core/testing';
import type { SaveProblem } from '../../resume-saving/resume-saving';
import { SaveProblemLine } from './save-problem';

describe('SaveProblemLine', () => {
  const problems: readonly [SaveProblem, string][] = [
    [{ kind: 'unreachable' }, 'Try “Save as @10” again.'],
    [{ kind: 'rateLimited', seconds: 30 }, 'in 30 s'],
    [{ kind: 'tooManyRevisions', limit: 100 }, 'limit of 100 revisions'],
    [{ kind: 'storageFull' }, 'storage is full'],
    [{ kind: 'tooLarge' }, 'too large'],
    [{ kind: 'unknownRevision' }, 'no longer exists'],
    [{ kind: 'invalid', fields: [], message: null }, 'rejected some fields'],
    [{ kind: 'invalid', fields: [], message: 'Unknown field.' }, 'Unknown field.'],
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
