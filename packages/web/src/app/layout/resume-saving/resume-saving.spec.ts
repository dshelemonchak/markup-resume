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

  it('saves the draft and becomes clean at the new revision', async () => {
    const { drafts, saving, result, request, sent } = send();
    expect(sent).toEqual({ ...RESUME_CONTENT_FIXTURE, title: 'Mine' });
    request.flush({ revision: 10, saved: true });

    expect(await result).toBe(10);
    expect(saving.state('cv')).toEqual({ savedAs: 10 });
    expect(drafts.dirty('cv')).toBe(false);
    expect(drafts.revisions('cv')).toEqual({ basedOn: 10, seen: 10 });
  });

  it('claims no save when the server had nothing to write', async () => {
    const { saving, result, request } = send();
    request.flush({ revision: 9, saved: false });

    expect(await result).toBe(9);
    expect(saving.state('cv')).toEqual({});
  });

  it('stops at a newer revision, then saves over it once it was seen', async () => {
    const { drafts, saving, http, result, request } = send();
    request.flush(
      { error: 'revision-conflict', revision: 10, author: 'claude' },
      { status: 409, statusText: 'Conflict' },
    );
    expect(await result).toBeNull();
    expect(saving.conflictingRevision('cv')).toBe(10);
    expect(await saving.save('cv')).toBeNull();
    http.expectNone((again) => again.method === 'POST');

    drafts.see('cv', 10);
    expect(saving.conflictingRevision('cv')).toBeNull();
    const second = saving.save('cv');
    http.expectOne('/api/v1/resumes/cv/revisions?basedOn=9&seen=10').flush({ revision: 11, saved: true });
    expect(await second).toBe(11);
  });

  it('puts a rejected field on its row', async () => {
    const { drafts, saving, result, request } = send();
    request.flush(
      {
        error: 'invalid-content',
        problems: [{ path: 'person.contacts[1].label', code: 'required', message: '' }],
      },
      { status: 422, statusText: 'Unprocessable' },
    );

    expect(await result).toBeNull();
    expect(saving.state('cv').problem).toMatchObject({
      kind: 'invalid',
      message: null,
      fields: [{ key: drafts.draft('cv')!.person.contacts[1]!.key, field: 'label', code: 'required' }],
    });
  });

  it.each([
    [429, { error: 'rate-limited' }, { 'Retry-After': '42' }, { kind: 'rateLimited', seconds: 42 }],
    [413, 'Request Entity Too Large', {}, { kind: 'tooLarge' }],
    [409, { error: 'too-many-revisions', limit: 100 }, {}, { kind: 'tooManyRevisions', limit: 100 }],
    [409, { error: 'storage-full' }, {}, { kind: 'storageFull' }],
    [404, { error: 'unknown-revision' }, {}, { kind: 'unknownRevision' }],
    [404, { error: 'not-found' }, {}, { kind: 'other' }],
  ])('keeps the edits and says why after %i %o', async (status, body, headers, problem) => {
    const { drafts, saving, result, request } = send();
    request.flush(body, { status, statusText: 'x', headers: headers as Record<string, string> });

    expect(await result).toBeNull();
    expect(saving.state('cv')).toEqual({ problem });
    expect(drafts.draft('cv')!.title).toBe('Mine');
  });

  it('stays saving when its revision is loaded before the answer', async () => {
    const { saving, result, request } = send();
    saving.confirm('cv', 10);
    expect(saving.state('cv').saving).toBe(true);
    request.flush({ revision: 10, saved: true });

    expect(await result).toBe(10);
    expect(saving.state('cv')).toEqual({ savedAs: 10 });
  });

  it('forgets drafts and states on sign-out, also for a save still on its way', async () => {
    const { drafts, saving, result, request } = send();
    saving.clear();
    expect(drafts.draft('cv')).toBeUndefined();
    expect(saving.state('cv')).toEqual({});
    request.flush(
      { error: 'revision-conflict', revision: 11, author: 'user' },
      { status: 409, statusText: 'Conflict' },
    );

    expect(await result).toBeNull();
    expect(saving.state('cv')).toEqual({});
  });
});
