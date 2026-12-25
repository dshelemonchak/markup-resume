import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { WIDE_SCREEN } from '../../../ui/breakpoints';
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

  it('keeps one editor while the screen crosses the wide breakpoint', () => {
    let cross: (event: { matches: boolean }) => void = () => {};
    vi.stubGlobal('matchMedia', (query: string) => ({
      matches: query === WIDE_SCREEN,
      addEventListener: (_: string, listener: typeof cross) => {
        if (query === WIDE_SCREEN) {
          cross = listener;
        }
      },
    }));
    const fixture = TestBed.createComponent(ResumePanel);
    fixture.componentRef.setInput('slug', 'first');
    TestBed.tick();
    const root = fixture.nativeElement as HTMLElement;
    const editor = root.querySelector('mr-resume-editor');
    expect(root.querySelector('.close')).toBeNull();

    cross({ matches: false });
    TestBed.tick();

    expect(root.querySelector('mr-resume-editor')).toBe(editor);
    expect(root.querySelector('.close')).not.toBeNull();
    expect(root.querySelector('dialog')!.hasAttribute('open')).toBe(false);
    TestBed.inject(HttpTestingController).expectOne('/api/v1/resumes/first/content');
    vi.unstubAllGlobals();
  });
});
