import { TestBed } from '@angular/core/testing';
import type { ResumeContent } from '../resume-content/resume-content';
import { RESUME_CONTENT_FIXTURE } from '../resume-content/resume-content.fixture';
import { ResumeDrafts } from './resume-draft';
import { toContent } from './resume-draft-content';

describe('ResumeDrafts', () => {
  const opened = () => {
    const drafts = TestBed.inject(ResumeDrafts);
    drafts.open('cv', RESUME_CONTENT_FIXTURE, 1);
    return drafts;
  };
  const rename = (drafts: ResumeDrafts, title: string) => {
    const draft = drafts.draft('cv');
    if (draft) {
      drafts.set('cv', { ...draft, title });
    }
  };

  it('opens a clean draft', () => {
    const drafts = opened();

    expect(drafts.draft('cv')?.title).toBe(RESUME_CONTENT_FIXTURE.title);
    expect(drafts.dirty('cv')).toBe(false);
  });

  it('keeps an edited draft when the slug is opened again', () => {
    const drafts = opened();
    rename(drafts, 'New');
    drafts.open('cv', { ...RESUME_CONTENT_FIXTURE, title: 'Newer' }, 2);

    expect(drafts.draft('cv')?.title).toBe('New');
    expect(drafts.dirty('cv')).toBe(true);
    expect(drafts.revisions('cv')).toEqual({ basedOn: 1, seen: 1 });
  });

  it('keeps a clean draft and its row keys at the same revision', () => {
    const drafts = opened();
    const draft = drafts.draft('cv');
    drafts.open('cv', RESUME_CONTENT_FIXTURE, 1);

    expect(drafts.draft('cv')).toBe(draft);
  });

  it('replaces a clean draft with a new revision', () => {
    const drafts = opened();
    drafts.open('cv', { ...RESUME_CONTENT_FIXTURE, title: 'Newer' }, 2);

    expect(drafts.draft('cv')?.title).toBe('Newer');
    expect(drafts.dirty('cv')).toBe(false);
    expect(drafts.revisions('cv')).toEqual({ basedOn: 2, seen: 2 });
  });

  it('remembers the revision seen while keeping the edits', () => {
    const drafts = opened();
    rename(drafts, 'New');
    drafts.see('cv', 2);

    expect(drafts.draft('cv')?.title).toBe('New');
    expect(drafts.revisions('cv')).toEqual({ basedOn: 1, seen: 2 });
  });

  it('discards back to the base', () => {
    const drafts = opened();
    rename(drafts, 'New');
    drafts.discard('cv');

    expect(drafts.draft('cv')?.title).toBe(RESUME_CONTENT_FIXTURE.title);
    expect(drafts.dirty('cv')).toBe(false);
  });

  it('restores a discarded draft until the next edit', () => {
    const drafts = opened();
    rename(drafts, 'New');
    drafts.discard('cv');
    drafts.open('cv', { ...RESUME_CONTENT_FIXTURE, title: 'Newer' }, 2);
    drafts.undoDiscard('cv');

    expect(drafts.draft('cv')?.title).toBe('New');
    expect(drafts.revisions('cv')).toEqual({ basedOn: 1, seen: 1 });
    expect(drafts.canUndoDiscard('cv')).toBe(false);

    drafts.discard('cv');
    rename(drafts, 'Other');
    expect(drafts.canUndoDiscard('cv')).toBe(false);
  });

  it('keeps the earlier undo when a clean draft is discarded', () => {
    const drafts = opened();
    rename(drafts, 'New');
    drafts.discard('cv');
    const clean = drafts.draft('cv');
    drafts.discard('cv');

    expect(drafts.draft('cv')).not.toBe(clean);
    drafts.undoDiscard('cv');
    expect(drafts.draft('cv')?.title).toBe('New');
  });

  it('ignores a slug that was never opened', () => {
    const drafts = opened();

    expect(drafts.draft('other')).toBeUndefined();
    expect(drafts.dirty('other')).toBe(false);
    expect(drafts.revisions('other')).toBeUndefined();
  });

  it('warns before the page unloads only while something is unsaved', () => {
    const drafts = opened();
    const unload = () => {
      TestBed.tick();
      const event = new Event('beforeunload', { cancelable: true });
      window.dispatchEvent(event);
      return event.defaultPrevented;
    };
    expect(unload()).toBe(false);

    rename(drafts, 'New');
    expect(drafts.anyDirty()).toBe(true);
    expect(unload()).toBe(true);

    drafts.clear();
    expect(unload()).toBe(false);
  });

  it('takes a loaded revision equal to what was sent as the save, keeping later edits', () => {
    const drafts = opened();
    rename(drafts, 'Sent');
    const sent = toContent(drafts.draft('cv')!);
    drafts.sending('cv', sent);
    rename(drafts, 'Typed since');

    expect(drafts.open('cv', { ...RESUME_CONTENT_FIXTURE, title: 'Claude' }, 2)).toBe(false);
    const reordered = Object.fromEntries(Object.entries(sent).reverse()) as unknown as ResumeContent;
    expect(drafts.open('cv', reordered, 3)).toBe(true);

    expect(drafts.draft('cv')?.title).toBe('Typed since');
    expect(drafts.revisions('cv')).toEqual({ basedOn: 3, seen: 3 });
    expect(drafts.dirty('cv')).toBe(true);
  });

  describe('while a save is on its way', () => {
    const land = {
      answered: (drafts: ResumeDrafts, sent: ResumeContent) => drafts.saved('cv', sent, 2),
      loaded: (drafts: ResumeDrafts, sent: ResumeContent) => drafts.open('cv', sent, 2),
    };
    const sending = () => {
      const drafts = opened();
      rename(drafts, 'Sent');
      const sent = toContent(drafts.draft('cv')!);
      drafts.sending('cv', sent);
      return { drafts, sent };
    };

    it.each(['answered', 'loaded'] as const)('keeps an edit typed back to the old text (%s)', (how) => {
      const { drafts, sent } = sending();
      rename(drafts, RESUME_CONTENT_FIXTURE.title);
      land[how](drafts, sent);

      expect(drafts.draft('cv')?.title).toBe(RESUME_CONTENT_FIXTURE.title);
      expect(drafts.dirty('cv')).toBe(true);
      expect(drafts.revisions('cv')).toEqual({ basedOn: 2, seen: 2 });
    });

    it.each(['answered', 'loaded'] as const)('shows the saved text after Discard (%s)', (how) => {
      const { drafts, sent } = sending();
      drafts.discard('cv');
      land[how](drafts, sent);

      expect(drafts.draft('cv')?.title).toBe('Sent');
      expect(drafts.dirty('cv')).toBe(false);
    });

    it('ignores a late answer older than the revision already open', () => {
      const { drafts, sent } = sending();
      drafts.open('cv', sent, 2);
      drafts.open('cv', { ...RESUME_CONTENT_FIXTURE, title: 'Claude' }, 3);
      drafts.saved('cv', sent, 2);

      expect(drafts.draft('cv')?.title).toBe('Claude');
      expect(drafts.revisions('cv')).toEqual({ basedOn: 3, seen: 3 });
    });
  });
});
