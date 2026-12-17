import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, UrlTree, type ActivatedRouteSnapshot, type RouterStateSnapshot } from '@angular/router';
import { signedInGuard } from './signed-in-guard';

class FakeEventSource {
  static readonly CLOSED = 2;
  readyState = 1;
  addEventListener(): void {}
  close(): void {}
}

describe('signedInGuard', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    vi.stubGlobal('EventSource', FakeEventSource);
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => vi.unstubAllGlobals());

  function run(): Promise<boolean | UrlTree> {
    const result = TestBed.runInInjectionContext(() =>
      signedInGuard({} as ActivatedRouteSnapshot, {} as RouterStateSnapshot),
    );
    return new Promise((resolve) =>
      (result as import('rxjs').Observable<boolean | UrlTree>).subscribe(resolve),
    );
  }

  it('waits for the current user before deciding', async () => {
    let decided = false;
    const decision = run().then((value) => {
      decided = true;
      return value;
    });
    TestBed.tick();
    await Promise.resolve();
    expect(decided).toBe(false);
    http.expectOne('/api/v1/user').flush({ name: 'Alex' });
    await Promise.resolve();
    TestBed.tick();
    expect(await decision).toBe(true);
  });

  it('lets a signed-in user through', async () => {
    const decision = run();
    TestBed.tick();
    http.expectOne('/api/v1/user').flush({ name: 'Alex' });
    await Promise.resolve();
    TestBed.tick();
    expect(await decision).toBe(true);
  });

  it('sends a signed-out user to the landing page', async () => {
    const decision = run();
    TestBed.tick();
    http.expectOne('/api/v1/user').flush(null, { status: 401, statusText: 'Unauthorized' });
    await Promise.resolve();
    TestBed.tick();
    const result = await decision;
    expect(result instanceof UrlTree && TestBed.inject(Router).serializeUrl(result)).toBe('/');
  });
});
