import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed, type ComponentFixture } from '@angular/core/testing';
import { sessionExpiryInterceptor } from '../../api/session-expiry';
import type { Application } from '../application';
import { anApplication } from '../application-fixture';
import { PHONE, WIDE_SCREEN } from '../../ui/breakpoints';
import { Applications } from './applications';

const APPLICATIONS: readonly Application[] = [
  anApplication(),
  anApplication({
    id: 'b',
    company: 'Company B',
    position: 'Fullstack Engineer (Node, Angular)',
    status: 'applied',
    sentRevision: 'fullstack@3',
    appliedAt: '2026-11-08T10:00:00.000Z',
    updatedAt: '2026-11-08T10:00:00.000Z',
  }),
  anApplication({
    id: 'c',
    company: 'Company C',
    position: 'Frontend Lead',
    status: 'saved',
    stack: 'Angular, RxJS',
    sentRevision: null,
    hasLetter: false,
    appliedAt: null,
    updatedAt: '2026-11-07T10:00:00.000Z',
  }),
  anApplication({
    id: 'd',
    company: null,
    position: null,
    vacancyUrl: null,
    status: 'noReply',
    sentRevision: 'node-backend@2',
    resumeDeleted: true,
    appliedAt: '2026-11-03T10:00:00.000Z',
  }),
  anApplication({
    id: 'g',
    company: 'Company G',
    position: 'TypeScript Developer',
    status: 'applied',
    sentRevision: 'fullstack@2',
    appliedAt: '2026-10-22T10:00:00.000Z',
  }),
];

class FakeEventSource {
  static readonly CLOSED = 2;
  static last: FakeEventSource | undefined;
  readyState = 1;
  private readonly listeners = new Map<string, () => void>();
  constructor() {
    FakeEventSource.last = this;
  }
  addEventListener(type: string, listener: () => void): void {
    this.listeners.set(type, listener);
  }
  emit(type: string): void {
    this.listeners.get(type)?.();
  }
  close(): void {}
}

async function open(applications: readonly Application[] | 'fail') {
  const fixture = TestBed.createComponent(Applications);
  const http = TestBed.inject(HttpTestingController);
  TestBed.tick();
  http.expectOne('/api/v1/user').flush({ name: 'Alex' });
  await Promise.resolve();
  TestBed.tick();
  http.expectOne('/api/v1/resumes').flush([]);
  http.expectOne('/api/v1/claude/sessions').flush([]);
  const request = http.expectOne('/api/v1/applications');
  if (applications === 'fail') {
    request.flush(null, { status: 500, statusText: 'Server Error' });
  } else {
    request.flush(applications);
  }
  await fixture.whenStable();
  return fixture;
}

function companies(root: HTMLElement): string[] {
  return [...root.querySelectorAll('tbody .company')].map((cell) => cell.textContent?.trim() ?? '');
}

function filterButton(root: HTMLElement, label: string): HTMLButtonElement {
  const button = [...root.querySelectorAll<HTMLButtonElement>('mr-filter-chips button')].find((candidate) =>
    candidate.textContent?.trim().startsWith(label),
  );
  if (!button) {
    throw new Error(`No filter "${label}"`);
  }
  return button;
}

async function search(fixture: ComponentFixture<Applications>, text: string): Promise<void> {
  const input = (fixture.nativeElement as HTMLElement).querySelector<HTMLInputElement>(
    'mr-search-field input',
  )!;
  input.value = text;
  input.dispatchEvent(new Event('input'));
  await fixture.whenStable();
}

function setScreen(screen: 'wide' | 'phone'): void {
  const matching = screen === 'wide' ? WIDE_SCREEN : PHONE;
  window.matchMedia = (query: string) => ({ matches: query === matching, media: query }) as MediaQueryList;
}

function row(root: HTMLElement, company: string): HTMLTableRowElement {
  return [...root.querySelectorAll<HTMLTableRowElement>('tr[mr-application-row]')].find((candidate) =>
    candidate.textContent?.includes(company),
  )!;
}

describe('Applications', () => {
  it('says so when the server fails', async () => {
    TestBed.resetTestingModule();
    vi.stubGlobal('EventSource', FakeEventSource);
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([sessionExpiryInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    const failed = await open('fail');
    expect((failed.nativeElement as HTMLElement).querySelector('[role="alert"]')?.textContent).toContain(
      'could not load your applications',
    );
    vi.unstubAllGlobals();
  });

  let fixture: ComponentFixture<Applications>;
  let root: HTMLElement;

  // jsdom has no modal dialogs; as in a browser, the close event comes after close() returns.
  beforeAll(() => {
    Object.assign(HTMLDialogElement.prototype, {
      show(this: HTMLDialogElement) {
        this.open = true;
      },
      showModal(this: HTMLDialogElement) {
        this.open = true;
      },
      close(this: HTMLDialogElement) {
        this.open = false;
        queueMicrotask(() => this.dispatchEvent(new Event('close')));
      },
    });
  });

  beforeEach(async () => {
    vi.stubGlobal('EventSource', FakeEventSource);
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([sessionExpiryInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    fixture = await open(APPLICATIONS);
    root = fixture.nativeElement as HTMLElement;
  });

  afterEach(() => vi.unstubAllGlobals());

  it('lists every application with its status, the revision sent and the date', () => {
    expect(companies(root)).toHaveLength(5);
    const first = root.querySelector('tbody tr')!;
    expect(first.querySelector('mr-application-status-chip')?.textContent?.trim()).toBe('Interview');
    expect(first.querySelector('mr-revision-tag')?.textContent?.trim()).toBe('angular-senior@7');
    expect(first.querySelector('time')?.textContent?.trim()).toBe('9 Nov');
    expect(root.querySelectorAll('tbody tr').item(2).textContent).toContain('Not sent yet');
    expect(root.querySelectorAll('tbody tr').item(2).querySelector('mr-revision-tag')).toBeNull();
  });

  it('dates a row by its applied date, else by its last update', () => {
    const dates = [...root.querySelectorAll('tbody time')].map((time) => time.textContent?.trim());
    expect(dates).toEqual(['9 Nov', '8 Nov', '7 Nov', '3 Nov', '22 Oct']);
  });

  it('renders null fields as a placeholder, never as "null"', () => {
    const nullRow = root.querySelectorAll('tbody tr').item(3);
    expect(nullRow.textContent).toContain('No company');
    expect(nullRow.querySelector('mr-revision-tag')?.textContent?.trim()).toBe('node-backend@2');
    expect(root.textContent).not.toContain('null');
  });

  it('counts each status and narrows the list to the one picked', async () => {
    expect(filterButton(root, 'All').getAttribute('aria-pressed')).toBe('true');
    expect(filterButton(root, 'Applied').querySelector('.count')?.textContent).toBe('2');

    filterButton(root, 'Applied').click();
    await fixture.whenStable();

    expect(companies(root)).toEqual(['Company B', 'Company G']);
    expect(filterButton(root, 'Applied').getAttribute('aria-pressed')).toBe('true');
    expect(filterButton(root, 'All').getAttribute('aria-pressed')).toBe('false');
  });

  it('searches company and position, and the counts follow the search', async () => {
    await search(fixture, 'angular');

    expect(companies(root)).toEqual(['Company A', 'Company B']);
    expect(filterButton(root, 'All').querySelector('.count')?.textContent).toBe('2');
    expect(filterButton(root, 'Offer').querySelector('.count')?.textContent).toBe('0');
  });

  it('searches over rows with null fields without matching "null"', async () => {
    await search(fixture, 'null');
    expect(companies(root)).toEqual([]);
    await search(fixture, 'frontend');
    expect(companies(root)).toEqual(['Company C']);
  });

  it('says so when nothing matches', async () => {
    await search(fixture, 'no such company');

    expect(root.querySelector('table')).toBeNull();
    expect(root.querySelector('.empty-title')?.textContent?.trim()).toBe('No applications match');
  });

  it('shows the first application beside the list, and the row clicked anywhere on a wide screen', async () => {
    setScreen('wide');
    const aside = () => root.querySelector('.details-aside h2')?.textContent?.trim();
    expect(aside()).toBe('Company A');

    row(root, 'No company').querySelector<HTMLElement>('.updated')!.click();
    await fixture.whenStable();

    expect(aside()).toBe('No company');
    expect(row(root, 'No company').querySelector('button')?.getAttribute('aria-current')).toBe('true');
    expect(root.querySelector('dialog')?.open).toBe(false);
  });

  it('opens the details on a phone as a bar, expands them on a tap and closes them', async () => {
    setScreen('phone');
    const dialog = root.querySelector('dialog')!;

    root.querySelectorAll<HTMLButtonElement>('mr-application-card button').item(2).click();
    await fixture.whenStable();

    expect(dialog.open).toBe(true);
    expect(dialog.classList).toContain('collapsed');
    expect(dialog.querySelector('.grabber')?.textContent).toContain('Company C');
    expect(root.querySelector('.page')?.classList).toContain('with-sheet');

    dialog.querySelector<HTMLButtonElement>('.grabber button')!.click();
    await fixture.whenStable();
    expect(dialog.classList).not.toContain('collapsed');
    expect(dialog.querySelector('h2')?.textContent?.trim()).toBe('Company C');
    expect(dialog.textContent).toContain('Nothing sent yet.');
    expect(document.documentElement.classList).toContain('mr-sheet-raised');

    dialog.querySelector<HTMLButtonElement>('[aria-label="Close details"]')!.click();
    await fixture.whenStable();
    expect(dialog.open).toBe(false);
    expect(dialog.querySelector('mr-application-details')).toBeNull();
    expect(root.querySelector('.page')?.classList).not.toContain('with-sheet');
    expect(document.documentElement.classList).not.toContain('mr-sheet-raised');
  });

  it('shows the stack in the table and the card, nothing when it is null', () => {
    const rows = root.querySelectorAll('tbody tr');
    expect(rows.item(2).querySelector('.stack')?.textContent?.trim()).toBe('Angular, RxJS');
    expect(rows.item(0).querySelector('.stack')?.textContent?.trim()).toBe('');
    const cards = root.querySelectorAll('mr-application-card');
    expect(cards.item(2).querySelector('.stack')?.textContent?.trim()).toBe('Angular, RxJS');
    expect(cards.item(0).querySelector('.stack')).toBeNull();
  });

  it('reloads the list when the server reports changed applications', async () => {
    const http = TestBed.inject(HttpTestingController);
    FakeEventSource.last!.emit('applications-changed');
    TestBed.tick();
    http.expectOne('/api/v1/applications').flush([APPLICATIONS[0]]);
    await fixture.whenStable();
    expect(companies(root)).toEqual(['Company A']);
  });
});

describe('Applications without any application', () => {
  it('says there are none yet, not that none match', async () => {
    vi.stubGlobal('EventSource', FakeEventSource);
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([sessionExpiryInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    const empty = await open([]);
    const text = (empty.nativeElement as HTMLElement).textContent;
    expect(text).toContain('No applications yet');
    expect(text).not.toContain('No applications match');
    vi.unstubAllGlobals();
  });
});
