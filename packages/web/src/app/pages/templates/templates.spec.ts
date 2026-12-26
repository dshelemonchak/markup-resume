import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Templates } from './templates';

describe('Templates', () => {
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

  function render() {
    const fixture = TestBed.createComponent(Templates);
    const http = TestBed.inject(HttpTestingController);
    TestBed.tick();
    http.expectOne('/api/v1/user').flush(null, { status: 401, statusText: 'Unauthorized' });
    return { fixture, http, root: fixture.nativeElement as HTMLElement };
  }

  it('says it is loading', () => {
    const { fixture, root } = render();
    fixture.detectChanges();
    expect(root.querySelector('[role="status"]')?.textContent).toContain('Loading templates');
    expect(root.querySelector('h1')?.textContent).toContain('Templates');
    expect(root.textContent).toContain('pick the template in the CV editor');
  });

  it('says the templates failed to load, and shows the loading line while Retry asks again', async () => {
    const { fixture, http, root } = render();
    const fail = () =>
      http.expectOne('/api/v1/templates').flush('boom', { status: 500, statusText: 'Server Error' });
    const retry = () => {
      root.querySelector<HTMLButtonElement>('[role="alert"] button')!.click();
      TestBed.tick();
      fixture.detectChanges();
      expect(root.querySelector('[role="alert"]')).toBeNull();
      expect(root.querySelector('[role="status"]')?.textContent).toContain('Loading templates');
    };
    fail();
    await fixture.whenStable();
    expect(root.querySelector('[role="alert"]')?.textContent).toContain('Could not load the templates.');

    retry();
    fail();
    await fixture.whenStable();
    expect(root.querySelector('[role="alert"]')?.textContent).toContain('Could not load the templates.');
    expect(root.querySelector('.state[role="status"]')).toBeNull();

    retry();
    http.expectOne('/api/v1/templates').flush([{ name: 'classic' }]);
    await fixture.whenStable();
    expect(root.querySelector('[role="alert"]')).toBeNull();
    expect(root.querySelector('.state[role="status"]')).toBeNull();
    expect(root.querySelectorAll('mr-template-card').length).toBe(1);
  });

  it('shows one card per template, then the one about templates to come', async () => {
    const { fixture, http, root } = render();
    http.expectOne('/api/v1/templates').flush([{ name: 'classic' }, { name: 'formal' }, { name: 'modern' }]);
    await fixture.whenStable();
    const names = [...root.querySelectorAll('mr-template-card h2')].map((name) => name.textContent?.trim());
    expect(names).toEqual(['Classic', 'Formal', 'Modern']);
    expect(root.querySelector('li:last-child h2')?.textContent?.trim()).toBe('More templates');
  });
});
