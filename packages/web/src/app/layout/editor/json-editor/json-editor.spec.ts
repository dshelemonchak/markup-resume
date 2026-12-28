import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { PHONE, WIDE_SCREEN } from '../../../ui/breakpoints';
import { RESUME_CONTENT_FIXTURE } from '../../resume-content/resume-content.fixture';
import type { ResumeContent } from '../../resume-content/resume-content';
import { ResumeDrafts } from '../../resume-draft/resume-draft';
import { toContent } from '../../resume-draft/resume-draft-content';
import { ResumeFieldErrors } from '../../resume-saving/resume-field-errors';
import { JsonEditor } from './json-editor';

const FORMATTED = JSON.stringify(RESUME_CONTENT_FIXTURE, null, 2);
const RENAMED = JSON.stringify({ ...RESUME_CONTENT_FIXTURE, title: 'Renamed' });

describe('JsonEditor', () => {
  const crossings = new Map<string, (event: { matches: boolean }) => void>();

  beforeAll(() => {
    Object.assign(HTMLDialogElement.prototype, {
      showModal(this: HTMLDialogElement) {
        this.open = true;
      },
      close(this: HTMLDialogElement) {
        this.open = false;
      },
    });
  });

  beforeEach(() => {
    crossings.clear();
    vi.stubGlobal('matchMedia', (query: string) => ({
      matches: false,
      addEventListener: (_: string, listener: (event: { matches: boolean }) => void) =>
        crossings.set(query, listener),
    }));
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), ResumeFieldErrors],
    });
  });

  afterEach(() => vi.unstubAllGlobals());

  function render() {
    const drafts = TestBed.inject(ResumeDrafts);
    drafts.open('cv', RESUME_CONTENT_FIXTURE, 1);
    drafts.open('other', { ...RESUME_CONTENT_FIXTURE, title: 'Other' }, 1);
    TestBed.inject(ResumeFieldErrors).slug.set('cv');
    const fixture = TestBed.createComponent(JsonEditor);
    fixture.componentRef.setInput('slug', 'cv');
    TestBed.tick();
    const root = fixture.nativeElement as HTMLElement;
    const settle = async () => {
      await new Promise((resolve) => setTimeout(resolve));
      TestBed.tick();
    };
    const open = async () => {
      fixture.componentInstance.open();
      await settle();
    };
    const area = () => root.querySelector('textarea')!;
    const type = async (text: string) => {
      area().value = text;
      area().dispatchEvent(new Event('input'));
      await settle();
    };
    const button = (text: string) =>
      [...root.querySelectorAll('button')].find((el) => el.textContent.trim() === text)!;
    const click = async (text: string) => {
      button(text).click();
      await settle();
    };
    const error = () => root.querySelector('.error')!.textContent.trim();
    return { drafts, fixture, root, settle, open, area, type, button, click, error };
  }

  it('renders the body from the first open on, with the draft as indented JSON', async () => {
    const { root, open, area } = render();
    expect(root.querySelector('textarea')).toBeNull();
    expect(root.querySelector('mr-save-bar')).toBeNull();

    await open();
    expect(root.querySelector('dialog')!.open).toBe(true);
    expect(root.querySelector('h2')!.textContent).toContain('Edit JSON');
    expect(area().value).toBe(FORMATTED);
    expect(area().labels[0]!.textContent).toContain('CV content as JSON');
    expect(area().getAttribute('spellcheck')).toBe('false');
    expect(area().hasAttribute('aria-invalid')).toBe(false);
    expect(area().parentElement).toBe(root.querySelector('mr-save-bar')!.parentElement);
  });

  it('writes valid JSON into the draft and keeps the text as typed', async () => {
    const { drafts, open, area, type, button } = render();
    await open();

    await type(RENAMED);
    expect(drafts.draft('cv')!.title).toBe('Renamed');
    expect(area().value).toBe(RENAMED);
    expect(button('Save as @2').disabled).toBe(false);
  });

  it('keeps broken text out of the draft, also over close and reopen', async () => {
    const { drafts, root, open, area, type, button, click, error } = render();
    await open();
    await type(RENAMED);
    const draft = drafts.draft('cv');

    await type('{');
    expect(drafts.draft('cv')).toBe(draft);
    expect(error()).toMatch(/^This is not valid JSON: \S/);
    expect(area().getAttribute('aria-invalid')).toBe('true');
    expect(area().getAttribute('aria-describedby')).toBe(root.querySelector('.error')!.id);
    expect(root.querySelector('.error')!.getAttribute('role')).toBe('status');
    expect(button('Save as @2').disabled).toBe(true);

    root.querySelector<HTMLButtonElement>('.close button')!.click();
    await open();
    expect(area().value).toBe('{');
    expect(button('Discard').disabled).toBe(false);
    await click('Discard');
    expect(area().value).toBe(FORMATTED);
  });

  it('treats an emptied field as broken JSON', async () => {
    const { drafts, open, area, type, button, error } = render();
    await open();
    await type(RENAMED);

    await type('');
    expect(error()).toMatch(/^This is not valid JSON: \S/);
    expect(area().getAttribute('aria-invalid')).toBe('true');
    expect(button('Save as @2').disabled).toBe(true);
    expect(drafts.draft('cv')!.title).toBe('Renamed');
  });

  it('names the wrong part of the content', async () => {
    const { open, type, error } = render();
    await open();

    await type('[]');
    expect(error()).toBe('Expected an object with the CV content');
    await type('{"title":"t","template":"classic"}');
    expect(error()).toBe('person: expected object');
  });

  it('gives the typed content back after Discard and Undo', async () => {
    const { drafts, open, area, type, click } = render();
    await open();
    await type(RENAMED);

    await click('Discard');
    expect(area().value).toBe(FORMATTED);
    await click('Undo');
    expect(toContent(drafts.draft('cv')!).title).toBe('Renamed');
    expect((JSON.parse(area().value) as ResumeContent).title).toBe('Renamed');
  });

  it('discards broken text over a clean draft', async () => {
    const { open, area, type, button, click, error } = render();
    await open();
    expect(button('Discard').disabled).toBe(true);

    await type('{');
    expect(button('Discard').disabled).toBe(false);
    await click('Discard');
    expect(area().value).toBe(FORMATTED);
    expect(error()).toBe('');
  });

  it('lists the problems of a rejected save until the content changes', async () => {
    const { root, settle, open, area, type, click } = render();
    document.body.append(root);
    await open();
    await type(RENAMED);
    await click('Save as @2');
    expect(area().readOnly).toBe(true);

    TestBed.inject(HttpTestingController)
      .expectOne('/api/v1/resumes/cv/revisions?basedOn=1&seen=1')
      .flush(
        {
          error: 'invalid-content',
          problems: [
            { path: 'person.contacts[1].label', code: 'required', message: 'must not be blank' },
            { path: null, code: 'invalid', message: 'Too long.' },
          ],
        },
        { status: 422, statusText: 'Unprocessable' },
      );
    await settle();
    await settle();
    const items = () => [...root.querySelectorAll('.problems li')].map((item) => item.textContent.trim());
    expect(items()).toEqual(['person.contacts[1].label: must not be blank', 'Too long.']);
    expect(area().readOnly).toBe(false);
    expect(document.activeElement).toBe(root.querySelector('.problems'));

    await type('{');
    expect(items()).toEqual([]);
    await type(RENAMED.replace('Renamed', 'Again'));
    expect(items()).toEqual([]);
    root.remove();
  });

  it('shows the JSON of another CV', async () => {
    const { fixture, settle, open, area, type } = render();
    await open();
    await type('{');

    fixture.componentRef.setInput('slug', 'other');
    await settle();
    expect((JSON.parse(area().value) as ResumeContent).title).toBe('Other');
  });

  it.each([WIDE_SCREEN, PHONE])('closes when %s changes and keeps the text', async (query) => {
    const { root, settle, open, area, type } = render();
    await open();
    await type('{');

    crossings.get(query)!({ matches: true });
    await settle();
    expect(root.querySelector('dialog')!.open).toBe(false);

    await open();
    expect(area().value).toBe('{');
  });
});
