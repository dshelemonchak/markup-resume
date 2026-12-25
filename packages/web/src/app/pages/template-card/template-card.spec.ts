import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ResumeApi } from '../../api/resume-api';
import { TemplateCard } from './template-card';

describe('TemplateCard', () => {
  beforeEach(() => {
    vi.stubGlobal(
      'ResizeObserver',
      class {
        observe(): void {}
        disconnect(): void {}
      },
    );
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
  });

  afterEach(() => vi.unstubAllGlobals());

  async function render(name = 'dev classic') {
    const fixture = TestBed.createComponent(TemplateCard);
    fixture.componentRef.setInput('template', { name });
    TestBed.tick();
    TestBed.inject(HttpTestingController)
      .expectOne('/api/v1/user')
      .flush(null, { status: 401, statusText: 'Unauthorized' });
    await fixture.whenStable();
    const url = TestBed.inject(ResumeApi).templateDocumentUrl(name);
    return { url, root: fixture.nativeElement as HTMLElement };
  }

  it('previews the example out of reach of focus and pointer', async () => {
    const { root, url } = await render();
    expect(root.querySelector('iframe')!.getAttribute('src')).toBe(url);
    expect(root.querySelector('iframe')!.closest('[inert]')).not.toBeNull();
  });

  it('links to the example, named after the template', async () => {
    const { root, url } = await render();
    const link = root.querySelector('a')!;
    expect(link.getAttribute('href')).toBe(url);
    expect(link.getAttribute('target')).toBe('_blank');
    expect(link.getAttribute('rel')).toBe('noopener');
    expect(link.textContent?.replace(/\s+/g, ' ').trim()).toBe('Open example: dev classic');
  });

  it('titles and describes a template it knows, and keeps the raw name in the prompt', async () => {
    const { root } = await render('formal');
    expect(root.querySelector('h2')!.textContent?.trim()).toBe('Formal');
    expect(root.querySelector('.description')!.textContent).toContain('ruled section headings');
    expect(root.querySelector('pre')!.textContent).toBe('Create a CV for me on the formal template.');
  });

  it('shows the raw name and no description for a template without texts', async () => {
    const { root } = await render('constructor');
    expect(root.querySelector('h2')!.textContent?.trim()).toBe('constructor');
    expect(root.querySelector('.description')).toBeNull();
    expect(root.textContent).not.toContain('templates.');
  });

  it('names each Copy button after its template', async () => {
    const formal = await render('formal');
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    const other = await render();
    const name = (root: HTMLElement) =>
      root.querySelector('mr-copy-block button')!.textContent?.replace(/\s+/g, ' ').trim();
    expect(name(formal.root)).toBe('Copy: formal');
    expect(name(other.root)).toBe('Copy: dev classic');
  });

  it('gives the prompt that names the template', async () => {
    const { root } = await render();
    expect(root.querySelector('pre')!.textContent).toBe('Create a CV for me on the dev classic template.');
  });
});
