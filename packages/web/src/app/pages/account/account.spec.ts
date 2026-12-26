import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { type ComponentFixture, TestBed } from '@angular/core/testing';
import { Account } from './account';

const SETTINGS = '/api/v1/user/settings';
const TEMPLATES = '/api/v1/templates';
const NAMES = [{ name: 'classic' }, { name: 'formal' }, { name: 'modern' }];
const FAILURE = { status: 500, statusText: 'Server Error' };

describe('Account', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
  });

  async function settle() {
    await new Promise((resolve) => setTimeout(resolve));
    TestBed.tick();
  }

  function render() {
    const fixture = TestBed.createComponent(Account);
    const http = TestBed.inject(HttpTestingController);
    TestBed.tick();
    http.expectOne('/api/v1/user').flush(null, { status: 401, statusText: 'Unauthorized' });
    return { fixture, http, root: fixture.nativeElement as HTMLElement };
  }

  async function load() {
    const page = render();
    page.http.expectOne(SETTINGS).flush({ defaultTemplate: 'modern' });
    page.http.expectOne(TEMPLATES).flush(NAMES);
    await settle();
    return { ...page, select: page.root.querySelector('select')! };
  }

  async function choose(fixture: ComponentFixture<Account>, template: string) {
    const select = (fixture.nativeElement as HTMLElement).querySelector('select')!;
    select.value = template;
    select.dispatchEvent(new Event('change'));
    await settle();
  }

  const status = (root: HTMLElement) => root.querySelector('[role="status"]')!.textContent.trim();
  const error = (root: HTMLElement) => root.querySelector('mr-select-field .error')?.textContent?.trim();

  it('shows the stored template', async () => {
    const { root, select } = await load();
    expect(root.querySelector('h1')!.textContent).toContain('Account');
    expect(root.querySelector('h2')!.textContent).toContain('Default template');
    expect([...select.options].map((option) => option.value)).toEqual(['classic', 'formal', 'modern']);
    expect(select.value).toBe('modern');
    const described = root.querySelector(`#${select.getAttribute('aria-describedby')}`)!;
    expect(described.textContent).toContain('when you name no template and it is not based on another CV');
    expect(status(root)).toBe('');
  });

  it('saves a choice at once', async () => {
    const { fixture, http, root, select } = await load();
    await choose(fixture, 'formal');
    const put = http.expectOne(SETTINGS);
    expect(put.request.method).toBe('PUT');
    expect(put.request.body).toEqual({ defaultTemplate: 'formal' });
    put.flush({ defaultTemplate: 'formal' });
    await settle();
    expect(status(root)).toBe('Saved');
    expect(select.value).toBe('formal');

    await choose(fixture, 'classic');
    expect(status(root)).toBe('');
    http.expectOne(SETTINGS).flush(null, FAILURE);
    await settle();
    expect(select.value).toBe('formal');
    expect(error(root)).toBe('Could not save the default template.');
  });

  it('returns to the stored template when saving fails', async () => {
    const { fixture, http, root, select } = await load();
    await choose(fixture, 'formal');
    http.expectOne(SETTINGS).flush(null, FAILURE);
    await settle();
    expect(select.value).toBe('modern');
    expect(select.getAttribute('aria-invalid')).toBe('true');
    expect(error(root)).toBe('Could not save the default template.');
    expect(status(root)).toBe('Could not save the default template.');
  });

  it('keeps the last of two quick choices', async () => {
    const { fixture, http, root, select } = await load();
    await choose(fixture, 'formal');
    await choose(fixture, 'classic');
    const first = http.expectOne(SETTINGS);
    expect(first.request.body).toEqual({ defaultTemplate: 'formal' });
    first.flush(null, FAILURE);
    await settle();
    expect(select.value).toBe('classic');
    expect(error(root)).toBeUndefined();

    const second = http.expectOne(SETTINGS);
    expect(second.request.body).toEqual({ defaultTemplate: 'classic' });
    second.flush({ defaultTemplate: 'classic' });
    await settle();
    expect(select.value).toBe('classic');
    expect(status(root)).toBe('Saved');
  });

  it('does not say Saved while a newer choice is on its way', async () => {
    const { fixture, http, root, select } = await load();
    await choose(fixture, 'formal');
    await choose(fixture, 'classic');
    http.expectOne(SETTINGS).flush({ defaultTemplate: 'formal' });
    await settle();
    expect(select.value).toBe('classic');
    expect(status(root)).toBe('');
    http.expectOne(SETTINGS).flush(null, FAILURE);
    await settle();
    expect(select.value).toBe('formal');
  });

  it('keeps showing a choice whose save ends after the user left the page and came back', async () => {
    const { fixture, http } = await load();
    await choose(fixture, 'formal');
    const put = http.expectOne(SETTINGS);
    fixture.destroy();

    const root = TestBed.createComponent(Account).nativeElement as HTMLElement;
    TestBed.tick();
    http.expectNone(SETTINGS);
    http.expectOne(TEMPLATES).flush(NAMES);
    await settle();
    expect(root.querySelector('select')!.value).toBe('formal');
    put.flush({ defaultTemplate: 'formal' });
    await settle();
    expect(root.querySelector('select')!.value).toBe('formal');
  });

  function comeBack(http: HttpTestingController) {
    const root = TestBed.createComponent(Account).nativeElement as HTMLElement;
    TestBed.tick();
    http.expectOne(TEMPLATES).flush(NAMES);
    return root;
  }

  it('asks for the setting again on every visit', async () => {
    const { fixture, http } = await load();
    fixture.destroy();
    const root = comeBack(http);
    http.expectOne(SETTINGS).flush({ defaultTemplate: 'formal' });
    await settle();
    expect(root.querySelector('select')!.value).toBe('formal');
  });

  it('says a save failed after the user left the page and came back', async () => {
    const { fixture, http } = await load();
    await choose(fixture, 'formal');
    const put = http.expectOne(SETTINGS);
    fixture.destroy();
    const root = comeBack(http);
    await settle();
    put.flush(null, FAILURE);
    await settle();
    expect(root.querySelector('select')!.value).toBe('modern');
    expect(error(root)).toBe('Could not save the default template.');
  });

  it('says once that a save failed while the user was away', async () => {
    const { fixture, http } = await load();
    await choose(fixture, 'formal');
    const put = http.expectOne(SETTINGS);
    fixture.destroy();
    put.flush(null, FAILURE);
    await settle();

    const back = TestBed.createComponent(Account);
    TestBed.tick();
    http.expectOne(TEMPLATES).flush(NAMES);
    http.expectOne(SETTINGS).flush({ defaultTemplate: 'modern' });
    await settle();
    expect(error(back.nativeElement as HTMLElement)).toBe('Could not save the default template.');
    back.destroy();

    const root = comeBack(http);
    http.expectOne(SETTINGS).flush({ defaultTemplate: 'modern' });
    await settle();
    expect(error(root)).toBeUndefined();
  });

  it.each([SETTINGS, TEMPLATES])('offers Retry when %s fails to load', async (failing) => {
    const { http, root } = render();
    const answers: Record<string, object> = { [SETTINGS]: { defaultTemplate: 'modern' }, [TEMPLATES]: NAMES };
    for (const url of [SETTINGS, TEMPLATES]) {
      const request = http.expectOne(url);
      if (url === failing) {
        request.flush(null, FAILURE);
      } else {
        request.flush(answers[url]!);
      }
    }
    await settle();
    expect(root.querySelector('[role="alert"]')!.textContent).toContain('Could not load your settings.');
    expect(root.querySelector('select')).toBeNull();

    root.querySelector<HTMLButtonElement>('[role="alert"] button')!.click();
    TestBed.tick();
    http.expectOne(failing).flush(answers[failing]!);
    await settle();
    expect(root.querySelector('[role="alert"]')).toBeNull();
    expect(root.querySelector('select')!.value).toBe('modern');
  });
});
