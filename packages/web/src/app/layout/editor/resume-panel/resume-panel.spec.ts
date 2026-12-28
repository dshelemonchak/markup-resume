import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { WIDE_SCREEN } from '../../../ui/breakpoints';
import { RESUME_CONTENT_FIXTURE } from '../../resume-content/resume-content.fixture';
import { ResumePanel } from './resume-panel';

describe('ResumePanel', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
  });

  it('loads the editor once the panel is first shown, and keeps it after closing', async () => {
    Object.assign(HTMLDialogElement.prototype, {
      showModal(this: HTMLDialogElement) {
        this.open = true;
      },
      close(this: HTMLDialogElement) {
        this.open = false;
        this.dispatchEvent(new Event('close'));
      },
    });
    vi.stubGlobal('matchMedia', () => ({ matches: false }));
    const fixture = TestBed.createComponent(ResumePanel);
    fixture.componentRef.setInput('slug', 'first');
    await fixture.whenStable();
    const root = fixture.nativeElement as HTMLElement;
    expect(root.querySelector('aside')!.getAttribute('aria-label')).toBe('Edit CV');
    expect(root.querySelector('mr-resume-editor')).toBeNull();

    fixture.componentInstance.open();
    TestBed.tick();
    const editor = root.querySelector('mr-resume-editor');
    expect(editor).not.toBeNull();

    root.querySelector<HTMLButtonElement>('.close button')!.click();
    TestBed.tick();
    expect(fixture.componentInstance.opened()).toBe(false);
    expect(root.querySelector('mr-resume-editor')).toBe(editor);
    vi.unstubAllGlobals();
  });

  it('opens the JSON editor once the draft has loaded', async () => {
    Object.assign(HTMLDialogElement.prototype, {
      showModal(this: HTMLDialogElement) {
        this.open = true;
      },
      close(this: HTMLDialogElement) {
        this.open = false;
      },
    });
    vi.stubGlobal('matchMedia', (query: string) => ({ matches: query === WIDE_SCREEN }));
    const fixture = TestBed.createComponent(ResumePanel);
    fixture.componentRef.setInput('slug', 'first');
    TestBed.tick();
    const root = fixture.nativeElement as HTMLElement;
    const button = root.querySelector<HTMLButtonElement>('.json button')!;
    expect(button.textContent.trim()).toBe('Edit JSON');
    expect(button.disabled).toBe(true);

    TestBed.inject(HttpTestingController)
      .expectOne('/api/v1/resumes/first/content')
      .flush({ revision: 1, author: 'user', content: RESUME_CONTENT_FIXTURE });
    await new Promise((resolve) => setTimeout(resolve));
    TestBed.tick();
    expect(button.disabled).toBe(false);

    button.click();
    TestBed.tick();
    expect(root.querySelector<HTMLDialogElement>('mr-json-editor dialog')!.open).toBe(true);
    vi.unstubAllGlobals();
  });

  it('keeps one editor while the screen crosses the wide breakpoint', () => {
    const listeners: ((event: { matches: boolean }) => void)[] = [];
    vi.stubGlobal('matchMedia', (query: string) => ({
      matches: query === WIDE_SCREEN,
      addEventListener: (_: string, listener: (typeof listeners)[number]) => {
        if (query === WIDE_SCREEN) {
          listeners.push(listener);
        }
      },
    }));
    const fixture = TestBed.createComponent(ResumePanel);
    fixture.componentRef.setInput('slug', 'first');
    TestBed.tick();
    const root = fixture.nativeElement as HTMLElement;
    const editor = root.querySelector('mr-resume-editor');
    expect(root.querySelector('.panel > .head > .close')).toBeNull();

    listeners.forEach((listener) => listener({ matches: false }));
    TestBed.tick();

    expect(root.querySelector('mr-resume-editor')).toBe(editor);
    expect(root.querySelector('.panel > .head > .close')).not.toBeNull();
    expect(root.querySelector('dialog')!.hasAttribute('open')).toBe(false);
    TestBed.inject(HttpTestingController).expectOne('/api/v1/resumes/first/content');
    vi.unstubAllGlobals();
  });
});
