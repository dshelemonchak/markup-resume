import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { injectDraftPreview } from './live-preview';
import type { PreviewMode } from '../preview-mode';
import { RESUME_CONTENT_FIXTURE } from '../resume-content/resume-content.fixture';
import { ResumeDrafts } from '../resume-draft/resume-draft';

describe('injectDraftPreview', () => {
  beforeEach(() => {
    vi.useFakeTimers();
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
  });

  afterEach(() => vi.useRealTimers());

  function setup() {
    const slug = signal<string | null>('cv');
    const mode = signal<PreviewMode>('visual');
    const preview = TestBed.runInInjectionContext(() => injectDraftPreview(slug, mode));
    const drafts = TestBed.inject(ResumeDrafts);
    const http = TestBed.inject(HttpTestingController);
    drafts.open('cv', RESUME_CONTENT_FIXTURE, 9);
    const edit = (title: string) => drafts.set('cv', { ...drafts.draft('cv')!, title });
    const wait = (ms: number) => {
      TestBed.tick();
      vi.advanceTimersByTime(ms);
    };
    const renders = () => http.match((request) => request.url === '/api/v1/resumes/render');
    return { slug, mode, preview, drafts, edit, wait, renders };
  }

  it('renders a dirty draft once typing pauses, and drops it once the draft is clean', () => {
    const { preview, drafts, edit, wait, renders } = setup();
    wait(1000);
    expect(renders()).toHaveLength(0);

    edit('M');
    wait(300);
    edit('Mine');
    wait(499);
    expect(renders()).toHaveLength(0);
    wait(1);
    const [request, ...others] = renders();
    expect(others).toHaveLength(0);
    expect(JSON.parse(request!.request.body as string)).toMatchObject({ title: 'Mine' });
    expect(request!.request.responseType).toBe('text');
    request!.flush('<p>Mine</p>');
    expect(preview()).toMatchObject({ html: '<p>Mine</p>', failed: false, basedOn: 9 });

    drafts.discard('cv');
    expect(preview()).toBeNull();
  });

  it('cancels a stale render and asks for the ATS version in ATS mode', () => {
    const { mode, edit, wait, renders } = setup();
    edit('Mine');
    wait(500);
    const [first] = renders();
    mode.set('ats');
    wait(500);
    expect(first!.cancelled).toBe(true);
    expect(renders()[0]!.request.params.get('mode')).toBe('ats');
  });

  it('keeps the last good page on an error, and waits for Retry-After', () => {
    const { preview, edit, wait, renders } = setup();
    edit('Mine');
    wait(500);
    renders()[0]!.flush('<p>Mine</p>');

    edit('Mine 2');
    wait(500);
    renders()[0]!.flush('{}', { status: 429, statusText: 'Too Many', headers: { 'Retry-After': '3' } });
    expect(preview()).toMatchObject({ html: '<p>Mine</p>', failed: true });
    wait(2999);
    expect(renders()).toHaveLength(0);
    wait(1);
    renders()[0]!.flush('<p>Mine 2</p>');
    expect(preview()).toMatchObject({ html: '<p>Mine 2</p>', failed: false });

    edit('Mine 3');
    wait(500);
    renders()[0]!.flush('{}', { status: 422, statusText: 'Invalid' });
    expect(preview()).toMatchObject({ html: '<p>Mine 2</p>', failed: true });
    wait(120_000);
    expect(renders()).toHaveLength(0);
  });

  it('does not show the page of one mode for the other', () => {
    const { mode, preview, edit, wait, renders } = setup();
    edit('Mine');
    wait(500);
    renders()[0]!.flush('<p>Mine</p>');
    mode.set('ats');
    wait(500);
    renders()[0]!.flush('{}', { status: 422, statusText: 'Invalid' });

    expect(preview()).toMatchObject({ html: null, failed: true });
  });

  it('tries again after the server could not be reached', () => {
    const { preview, edit, wait, renders } = setup();
    edit('Mine');
    wait(500);
    renders()[0]!.error(new ProgressEvent('error'));
    expect(preview()).toMatchObject({ failed: true });
    wait(5000);
    renders()[0]!.flush('<p>Mine</p>');

    expect(preview()).toMatchObject({ html: '<p>Mine</p>', failed: false });
  });

  it('shows nothing of another CV', () => {
    const { slug, preview, edit, wait, renders } = setup();
    edit('Mine');
    wait(500);
    renders()[0]!.flush('<p>Mine</p>');
    slug.set('other');
    expect(preview()).toBeNull();
  });
});
