import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { ConnectClaude } from '../connect-claude/connect-claude';
import { Shell } from './shell';

describe('Shell', () => {
  beforeEach(() => {
    vi.stubGlobal(
      'EventSource',
      class {
        addEventListener(): void {}
        close(): void {}
      },
    );
    TestBed.configureTestingModule({
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    });
  });

  afterEach(() => vi.unstubAllGlobals());

  it('puts the global header above the routed page', async () => {
    const fixture = TestBed.createComponent(Shell);
    TestBed.tick(); // the header asks who is signed in; the app stays unstable until it is answered
    TestBed.inject(HttpTestingController)
      .expectOne('/api/v1/user')
      .flush({ error: 'unauthenticated' }, { status: 401, statusText: 'Unauthorized' });
    await fixture.whenStable();
    const root = fixture.nativeElement as HTMLElement;
    expect(root.querySelector('.shell')?.firstElementChild?.tagName).toBe('MR-APP-HEADER');
    expect(root.querySelector('.content router-outlet')).not.toBeNull();
  });

  it('shows the connected Claude in the header, which opens the way to connect it', async () => {
    const open = vi.spyOn(ConnectClaude.prototype, 'open').mockImplementation(() => undefined);
    const fixture = TestBed.createComponent(Shell);
    const http = TestBed.inject(HttpTestingController);
    TestBed.tick();
    http.expectOne('/api/v1/user').flush({ name: 'Alex' });
    await Promise.resolve(); // the resource takes the answer in a microtask
    TestBed.tick();
    http.expectOne('/api/v1/resumes').flush([]);
    http.expectOne('/api/v1/claude/sessions').flush([
      {
        id: 's1',
        client: 'claude-ai',
        version: '1.0',
        connectedAt: '2026-10-28T10:00:00.000Z',
        lastActivityAt: null,
      },
    ]);
    await fixture.whenStable();

    const button = (fixture.nativeElement as HTMLElement).querySelector<HTMLButtonElement>(
      'mr-app-header .claude button',
    )!;
    expect(button.querySelector('.visually-hidden')!.textContent).toBe('Claude Desktop connected');
    button.click();
    expect(open).toHaveBeenCalledOnce();
    open.mockRestore();
  });
});
