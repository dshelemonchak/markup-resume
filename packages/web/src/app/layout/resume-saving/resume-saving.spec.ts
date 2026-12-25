import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { RESUME_CONTENT_FIXTURE } from '../resume-content/resume-content.fixture';
import { ResumeDrafts } from '../resume-draft/resume-draft';
import { ResumeSaving } from './resume-saving';

const SAVE_URL = '/api/v1/resumes/cv/revisions?basedOn=9&seen=9';
const CONTENT_URL = '/api/v1/resumes/cv/content';

describe('ResumeSaving', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
  });

  function send() {
    const drafts = TestBed.inject(ResumeDrafts);
    drafts.open('cv', RESUME_CONTENT_FIXTURE, 9);
    drafts.set('cv', { ...drafts.draft('cv')!, title: 'Mine' });
    const saving = TestBed.inject(ResumeSaving);
    const http = TestBed.inject(HttpTestingController);
    const result = saving.save('cv');
    const request = http.expectOne(SAVE_URL);
    const sent = request.request.body as typeof RESUME_CONTENT_FIXTURE;
    const settle = () => new Promise((resolve) => setTimeout(resolve));
    const loseAnswer = async () => {
      request.error(new ProgressEvent('error'));
      await settle();
    };
    return { drafts, saving, http, result, request, sent, loseAnswer };
  }

  it('recognises its own revision after the answer was lost', async () => {
    const { drafts, saving, http, result, sent, loseAnswer } = send();
    await loseAnswer();
    expect(saving.state('cv').saving).toBe(true);
    http.expectOne(CONTENT_URL).flush({ revision: 10, author: 'user', content: sent });

    expect(await result).toBe(10);
    expect(saving.state('cv')).toEqual({ savedAs: 10 });
    expect(drafts.dirty('cv')).toBe(false);
    expect(drafts.revisions('cv')).toEqual({ basedOn: 10, seen: 10 });
  });

  it('keeps edits made after the send as unsaved', async () => {
    const { drafts, saving, http, result, sent, loseAnswer } = send();
    drafts.set('cv', { ...drafts.draft('cv')!, title: 'Later' });
    await loseAnswer();
    http.expectOne(CONTENT_URL).flush({ revision: 10, author: 'user', content: sent });

    expect(await result).toBe(10);
    expect(drafts.draft('cv')!.title).toBe('Later');
    expect(drafts.dirty('cv')).toBe(true);
    expect(saving.conflictingRevision('cv')).toBeNull();
  });

  it('does not take a revision with other content for its own', async () => {
    const { drafts, saving, http, result, loseAnswer } = send();
    await loseAnswer();
    http
      .expectOne(CONTENT_URL)
      .flush({ revision: 10, author: 'claude', content: { ...RESUME_CONTENT_FIXTURE, title: 'Theirs' } });

    expect(await result).toBeNull();
    expect(saving.state('cv').problem).toEqual({ kind: 'unreachable' });
    expect(drafts.draft('cv')!.title).toBe('Mine');
    expect(drafts.revisions('cv')).toEqual({ basedOn: 9, seen: 9 });
  });

  it('reports the server as unreachable when the content does not load either', async () => {
    const { drafts, saving, http, result, loseAnswer } = send();
    await loseAnswer();
    http.expectOne(CONTENT_URL).error(new ProgressEvent('error'));

    expect(await result).toBeNull();
    expect(saving.state('cv')).toEqual({ problem: { kind: 'unreachable' } });
    expect(drafts.dirty('cv')).toBe(true);
  });

  it('reports no failure of edits that were discarded meanwhile', async () => {
    const { saving, http, result, loseAnswer } = send();
    saving.discard('cv');
    await loseAnswer();
    http.expectOne(CONTENT_URL).error(new ProgressEvent('error'));

    expect(await result).toBeNull();
    expect(saving.state('cv')).toEqual({});
  });

  it('keeps the draft and asks for nothing when the session ended', async () => {
    const { drafts, saving, http, result, request } = send();
    request.flush(null, { status: 401, statusText: 'Unauthorized' });

    expect(await result).toBeNull();
    expect(saving.state('cv')).toEqual({});
    expect(drafts.draft('cv')!.title).toBe('Mine');
    expect(drafts.dirty('cv')).toBe(true);
    http.expectNone(CONTENT_URL);
  });
});
