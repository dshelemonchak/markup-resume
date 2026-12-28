import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { ResumeApi } from '../../../api/resume-api';
import type { Experience, Projects } from '../../resume-content/resume-content';
import { RESUME_CONTENT_FIXTURE } from '../../resume-content/resume-content.fixture';
import { ResumeDrafts } from '../../resume-draft/resume-draft';
import { toContent, toDraft } from '../../resume-draft/resume-draft-content';
import { SaveBar } from '../save-bar/save-bar';
import { ResumeEditor } from './resume-editor';

const CONTENT_URL = '/api/v1/resumes/cv/content';
const LOADED = { revision: 9, author: 'user', content: RESUME_CONTENT_FIXTURE };
const TEMPLATES = [{ name: 'classic' }, { name: 'modern' }];
const FAILED = { status: 500, statusText: 'Server Error' };

describe('ResumeEditor', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
  });

  afterEach(() => vi.unstubAllGlobals());

  function render(user: object | null = null) {
    const fixture = TestBed.createComponent(ResumeEditor);
    fixture.componentRef.setInput('slug', 'cv');
    const http = TestBed.inject(HttpTestingController);
    TestBed.tick();
    if (user) {
      http.expectOne('/api/v1/user').flush(user);
    } else {
      http.expectOne('/api/v1/user').flush(null, { status: 401, statusText: 'Unauthorized' });
    }
    const root = fixture.nativeElement as HTMLElement;
    const settle = async () => {
      await new Promise((resolve) => setTimeout(resolve));
      TestBed.tick();
    };
    const load = async () => {
      http.expectOne(CONTENT_URL).flush(LOADED);
      http.expectOne('/api/v1/templates').flush(TEMPLATES);
      await fixture.whenStable();
    };
    const type = async (index: number, value: string) => {
      const field = root.querySelectorAll('input')[index]!;
      field.value = value;
      field.dispatchEvent(new Event('input'));
      await fixture.whenStable();
    };
    const button = (text: string) =>
      [...root.querySelectorAll('button')].find((el) => el.textContent.trim() === text)!;
    return { fixture, http, root, settle, load, type, button };
  }

  it('shows loading, then the collapsed sections of the CV', async () => {
    const { root, load, button } = render();
    expect(root.querySelector('.state')!.textContent).toContain('Loading the CV…');

    await load();
    expect(root.querySelector('.state')).toBeNull();
    expect(
      [...root.querySelectorAll('mr-form-section > section > .head .summary')].map((el) => el.textContent),
    ).toEqual([
      'Example — classic template · classic',
      'Alex Morgan · 4 contacts',
      '1 paragraph',
      '3 groups',
      '1 school · 2 degrees',
      '1 employer · 2 projects',
      '1 project',
      '2 languages',
    ]);
    expect(button('Save as @10').disabled).toBe(true);
    expect(button('Discard').disabled).toBe(true);
  });

  it('says that the CV did not load and tries again', async () => {
    const { http, root, settle, button } = render();
    http.expectOne(CONTENT_URL).flush('boom', FAILED);
    http.expectOne('/api/v1/templates').flush(TEMPLATES);
    await settle();
    expect(root.querySelector('[role="alert"]')!.textContent).toContain('Could not load the CV.');

    button('Try again').click();
    TestBed.tick();
    http.expectOne(CONTENT_URL).flush(LOADED);
    await settle();
    expect(root.querySelector('[role="alert"]')).toBeNull();
    expect(root.querySelector('mr-form-section')).not.toBeNull();
  });

  it('edits, discards and undoes, moving focus to the next control', async () => {
    const { fixture, root, load, type, button } = render();
    await load();
    document.body.append(root);
    const drafts = TestBed.inject(ResumeDrafts);

    await type(2, '');
    expect(toContent(drafts.draft('cv')!).person.headline).toBeNull();
    expect(root.querySelector('.status')!.textContent).toContain('Unsaved changes');

    button('Discard').click();
    await fixture.whenStable();
    expect(root.querySelectorAll('input')[2]!.value).toBe(RESUME_CONTENT_FIXTURE.person.headline);
    expect(root.querySelector('.status')!.textContent).toContain('Edits discarded');
    expect(document.activeElement).toBe(button('Undo'));

    button('Undo').click();
    await fixture.whenStable();
    expect(root.querySelectorAll('input')[2]!.value).toBe('');
    expect(document.activeElement).toBe(button('Discard'));
    root.remove();
  });

  it('edits a summary paragraph and a section title', async () => {
    const { fixture, root, load } = render();
    await load();
    const drafts = TestBed.inject(ResumeDrafts);
    const summary = root.querySelectorAll('mr-form-section')[2]!;
    summary.querySelector('button')!.click();
    await fixture.whenStable();

    const title = summary.querySelector('input')!;
    title.value = 'About';
    title.dispatchEvent(new Event('input'));
    await fixture.whenStable();
    const paragraph = summary.querySelector('textarea')!;
    paragraph.value = 'Short.';
    paragraph.dispatchEvent(new Event('input'));
    await fixture.whenStable();

    expect(toContent(drafts.draft('cv')!).sections[0]).toEqual({
      type: 'summary',
      title: 'About',
      paragraphs: ['Short.'],
    });
  });

  it('writes contacts and schools into the draft', async () => {
    const { fixture, root, load, button } = render();
    await load();

    button('Add contact').click();
    button('Add school').click();
    await fixture.whenStable();

    expect([...root.querySelectorAll('.summary')].map((el) => el.textContent)).toContain(
      '2 schools · 2 degrees',
    );
    const { person } = TestBed.inject(ResumeDrafts).draft('cv')!;
    expect(person.contacts).toHaveLength(5);
  });

  it('renders a draft whose date is not a date', async () => {
    const { fixture, root, load } = render();
    await load();
    const content = structuredClone(RESUME_CONTENT_FIXTURE);
    const index = content.sections.findIndex((section) => section.type === 'experience');
    Object.assign((content.sections[index] as Experience).items[0]!, { fromDate: 'abc' });

    TestBed.inject(ResumeDrafts).set('cv', toDraft(content));
    await fixture.whenStable();
    const section = root.querySelectorAll('mr-form-section')[index + 2]!;
    section.querySelector('button')!.click();
    await fixture.whenStable();

    expect(section.querySelector<HTMLInputElement>('mr-date-range input')!.value).toBe('abc');
  });

  it('stays clean after opening a CV whose own-project dates differ', async () => {
    const { fixture, http, root } = render();
    const content = structuredClone(RESUME_CONTENT_FIXTURE);
    Object.assign((content.sections[4] as Projects).items[0]!.projects[0]!, { fromDate: 'May 2000' });
    http.expectOne(CONTENT_URL).flush({ ...LOADED, content });
    http.expectOne('/api/v1/templates').flush(TEMPLATES);
    await fixture.whenStable();
    expect(TestBed.inject(ResumeDrafts).dirty('cv')).toBe(false);
    expect(root.querySelector('.status')!.textContent).not.toContain('Unsaved changes');
    http.verify();
  });

  it('switches the CV to another template', async () => {
    const { fixture, root, load } = render();
    await load();
    const select = root.querySelector('select')!;
    expect(select.value).toBe('classic');

    select.value = 'modern';
    select.dispatchEvent(new Event('change'));
    await fixture.whenStable();

    expect(TestBed.inject(ResumeDrafts).draft('cv')!.template).toBe('modern');
  });

  it('offers only the current template when the templates do not load', async () => {
    const { http, root, settle } = render();
    http.expectOne(CONTENT_URL).flush(LOADED);
    http.expectOne('/api/v1/templates').flush('boom', FAILED);
    await settle();

    expect([...root.querySelector('select')!.options].map((option) => option.value)).toEqual(['classic']);
    expect(root.textContent).toContain('Could not load the other templates.');
  });

  const listed = (revision: number) => [{ slug: 'cv', revision }];

  async function renderDirty() {
    vi.stubGlobal(
      'EventSource',
      class {
        addEventListener(): void {}
        close(): void {}
      },
    );
    const view = render({ name: 'Alex' });
    await Promise.resolve();
    TestBed.tick();
    view.http.expectOne('/api/v1/resumes').flush(listed(9));
    view.http.expectOne('/api/v1/claude/sessions').flush([]);
    await view.load();
    await view.type(0, 'Mine');
    const press = async (text: string) => {
      view.button(text).click();
      await view.fixture.whenStable();
    };
    const answer = async (body: unknown, status = 200, headers: Record<string, string> = {}) => {
      view.http
        .expectOne((request) => request.method === 'POST')
        .flush(body as object, { status, statusText: 'x', headers });
      await view.settle();
      if (status >= 500) {
        view.http.expectOne(CONTENT_URL).flush(LOADED);
        await view.settle();
      }
      await view.fixture.whenStable();
    };
    const status = () => view.root.querySelector('.status')!.textContent.trim();
    const drafts = TestBed.inject(ResumeDrafts);
    const changeElsewhere = async (revision: number, author: string) => {
      TestBed.inject(ResumeApi).revision.set(revision);
      TestBed.inject(ResumeApi).resumes.reload();
      TestBed.tick();
      view.http.expectOne(CONTENT_URL).flush({ ...LOADED, revision, author });
      view.http.expectOne('/api/v1/resumes').flush(listed(revision));
      await view.fixture.whenStable();
    };
    return { ...view, press, answer, status, drafts, changeElsewhere };
  }

  it('saves the draft once, read-only meanwhile, and becomes clean at the new revision', async () => {
    const { http, root, press, status, button, drafts } = await renderDirty();
    const form = root.querySelector('[role="form"]')!;

    await press('Save as @10');
    expect(button('Saving…').disabled).toBe(true);
    expect(button('Discard').disabled).toBe(false);
    expect(form.hasAttribute('inert')).toBe(true);
    button('Saving…').click();

    const request = http.expectOne('/api/v1/resumes/cv/revisions?basedOn=9&seen=9');
    expect(request.request.body).toEqual(toContent(drafts.draft('cv')!));
    request.flush({ revision: 10, saved: true });
    await new Promise((resolve) => setTimeout(resolve));
    TestBed.tick();
    expect(form.hasAttribute('inert')).toBe(false);
    expect(status()).toBe('Saved as @10');
    expect(button('Save as @11').disabled).toBe(true);
    expect(drafts.revisions('cv')).toEqual({ basedOn: 10, seen: 10 });
  });

  it('keeps edits made while the save was on its way', async () => {
    const { press, answer, drafts, button } = await renderDirty();
    await press('Save as @10');
    drafts.set('cv', { ...drafts.draft('cv')!, title: 'Later' });
    await answer({ revision: 10, saved: true });
    expect(drafts.draft('cv')!.title).toBe('Later');
    expect(button('Save as @11').disabled).toBe(false);
  });

  it('shows the saved content when Discard was pressed during the save', async () => {
    const { press, answer, drafts } = await renderDirty();
    await press('Save as @10');
    await press('Discard');
    await answer({ revision: 10, saved: true });
    expect(drafts.draft('cv')!.title).toBe('Mine');
    expect(drafts.dirty('cv')).toBe(false);
  });

  it('claims no save when there was nothing to write', async () => {
    const { press, answer, status, drafts } = await renderDirty();
    await press('Save as @10');
    await answer({ revision: 9, saved: false });
    expect(drafts.dirty('cv')).toBe(false);
    expect(status()).toBe('');
  });

  it.each([
    [500, { error: 'internal-error' }, {}, 'the server did not answer'],
    [503, { error: 'busy' }, { 'Retry-After': '5' }, 'the server did not answer'],
    [429, { error: 'rate-limited' }, { 'Retry-After': '42' }, 'Try again in 42 s.'],
    [409, { error: 'too-many-revisions', limit: 100 }, {}, 'limit of 100 revisions'],
    [409, { error: 'storage-full' }, {}, 'storage is full'],
    [413, 'Request Entity Too Large', {}, 'too large'],
    [404, { error: 'unknown-revision' }, {}, 'no longer exists'],
    [422, { error: 'invalid-content', problems: [] }, {}, 'rejected some fields'],
    [404, { error: 'not-found' }, {}, 'Could not save. Your edits are still here.'],
  ])('keeps the edits and says why after %i %o', async (code, body, headers, text) => {
    const { root, press, answer, button, drafts } = await renderDirty();
    await press('Save as @10');
    await answer(body, code, headers);
    expect(root.querySelector('mr-save-problem [role="alert"]')!.textContent).toContain(text);
    expect(drafts.draft('cv')!.title).toBe('Mine');
    expect(button('Save as @10').disabled).toBe(false);
  });

  it('says that the server did not answer at all', async () => {
    const { http, root, press, settle } = await renderDirty();
    await press('Save as @10');
    http.expectOne((request) => request.method === 'POST').error(new ProgressEvent('error'));
    await settle();
    http.expectOne(CONTENT_URL).error(new ProgressEvent('error'));
    await settle();
    expect(root.querySelector('mr-save-problem')!.textContent).toContain('the server did not answer');
  });

  it('puts a rejected field on its row, opens it after Save and clears on editing', async () => {
    const { root, press, answer, button, fixture } = await renderDirty();
    document.body.append(root);
    const index = RESUME_CONTENT_FIXTURE.sections.findIndex((section) => section.type === 'experience');

    await press('Save as @10');
    await answer(
      {
        error: 'invalid-content',
        problems: [{ path: `sections[${index}].items[0].projects[1].role`, code: 'required', message: '' }],
      },
      422,
    );

    const field = document.activeElement as HTMLInputElement;
    expect(field.getAttribute('aria-invalid')).toBe('true');
    expect(root.querySelector(`#${field.getAttribute('aria-describedby')}`)!.textContent).toBe(
      'Role is required',
    );
    expect(button('1 field needs attention')).toBeDefined();
    expect(root.querySelector('mr-save-problem')).toBeNull();

    const section = field.closest('mr-form-section')!;
    section.querySelector('button')!.click();
    await fixture.whenStable();
    expect(section.querySelector('.bad')!.textContent.trim()).toBe('1 error: role is required');

    button('1 field needs attention').click();
    await fixture.whenStable();
    expect(document.activeElement).toBe(field);

    field.value = 'Lead';
    field.dispatchEvent(new Event('input'));
    await fixture.whenStable();
    expect(field.hasAttribute('aria-invalid')).toBe(false);
    expect(button('1 field needs attention')).toBeUndefined();
    root.remove();
  });

  it('asks to choose after a 409, then saves over the newer revision', async () => {
    const { http, root, press, answer, button } = await renderDirty();
    await press('Save as @10');
    await answer({ error: 'revision-conflict', revision: 10, author: 'claude' }, 409);
    expect(root.querySelector('mr-conflict-notice')!.textContent).toContain('Claude saved @10');
    expect(button('Save as @11').disabled).toBe(true);

    await press('Keep editing');
    expect(root.querySelector('mr-conflict-notice')).toBeNull();
    expect(root.querySelector('.note')!.textContent).toContain('@11 will hold your version');
    await press('Save as @11');
    http.expectOne('/api/v1/resumes/cv/revisions?basedOn=9&seen=10').flush({ revision: 11, saved: true });
  });

  it('notices a revision saved elsewhere and reloads it on request', async () => {
    const { root, press, button, drafts, changeElsewhere } = await renderDirty();
    await changeElsewhere(10, 'user');
    expect(root.querySelector('mr-conflict-notice')!.textContent).toContain('@10 was saved');
    expect(root.querySelector('mr-conflict-notice')!.textContent).not.toContain('Claude');
    expect(button('Save as @11').disabled).toBe(true);
    expect(root.querySelector('input')!.value).toBe('Mine');

    await press('Reload @10');
    expect(root.querySelector('mr-conflict-notice')).toBeNull();
    expect(drafts.revisions('cv')).toEqual({ basedOn: 10, seen: 10 });
    expect(drafts.dirty('cv')).toBe(false);
  });

  it('takes the newer revision once the edits are typed back by hand', async () => {
    const { root, type, drafts, changeElsewhere } = await renderDirty();
    await changeElsewhere(10, 'claude');
    expect(root.querySelector('mr-conflict-notice')).not.toBeNull();

    await type(0, RESUME_CONTENT_FIXTURE.title);

    expect(root.querySelector('mr-conflict-notice')).toBeNull();
    expect(drafts.revisions('cv')).toEqual({ basedOn: 10, seen: 10 });
  });

  it('ignores the change event of its own save', async () => {
    const { root, press, answer, status, changeElsewhere } = await renderDirty();
    await press('Save as @10');
    await changeElsewhere(10, 'user');
    expect(root.querySelector('mr-conflict-notice')).toBeNull();
    await answer({ revision: 10, saved: true });
    expect(status()).toBe('Saved as @10');
  });

  it('does nothing more once destroyed while a save was running', async () => {
    const { fixture, http, load, type } = render();
    await load();
    await type(0, 'Mine');
    const saveBar = fixture.debugElement.query(By.directive(SaveBar)).componentInstance as unknown as {
      save(): Promise<void>;
    };
    const saving = saveBar.save();
    fixture.destroy();
    http.expectOne((request) => request.method === 'POST').flush({ revision: 10, saved: true });

    await expect(saving).resolves.toBeUndefined();
  });

  it('forgets the old save error on Discard', async () => {
    const { fixture, http, root, settle, load, type, button } = render();
    await load();
    await type(0, 'Mine');
    button('Save as @10').click();
    http.expectOne((request) => request.method === 'POST').flush('boom', FAILED);
    await settle();
    http.expectOne(CONTENT_URL).flush(LOADED);
    await settle();
    expect(root.querySelector('mr-save-problem')).not.toBeNull();

    button('Discard').click();
    await fixture.whenStable();
    await type(0, 'Again');
    expect(root.querySelector('mr-save-problem')).toBeNull();
  });

  it('takes its own revision as saved when the answer to the save was lost', async () => {
    const { fixture, http, root, settle, load, type, button } = render();
    await load();
    await type(0, 'Mine');
    button('Save as @10').click();
    const request = http.expectOne((sent) => sent.method === 'POST');
    request.error(new ProgressEvent('error'));
    await settle();
    http.expectOne(CONTENT_URL).error(new ProgressEvent('error'));
    await settle();

    TestBed.inject(ResumeApi).revision.update((revision) => revision + 1);
    TestBed.tick();
    http.expectOne(CONTENT_URL).flush({ ...LOADED, revision: 10, content: request.request.body as object });
    await settle();
    await fixture.whenStable();

    expect(TestBed.inject(ResumeDrafts).dirty('cv')).toBe(false);
    expect(root.querySelector('mr-conflict-notice')).toBeNull();
    expect(root.querySelector('.status')!.textContent).toContain('Saved as @10');
  });
});
