import { TestBed, type ComponentFixture } from '@angular/core/testing';
import { PHONE, WIDE_SCREEN } from '../../ui/breakpoints';
import { Applications } from './applications';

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
    fixture = TestBed.createComponent(Applications);
    root = fixture.nativeElement as HTMLElement;
    await fixture.whenStable();
  });

  it('lists every application with its status, the revision sent and the date', () => {
    expect(companies(root)).toHaveLength(7);
    const first = root.querySelector('tbody tr')!;
    expect(first.querySelector('mr-application-status-chip')?.textContent?.trim()).toBe('Interview');
    expect(first.querySelector('mr-revision-tag')?.textContent?.trim()).toBe('angular-senior@7');
    expect(first.querySelector('time')?.textContent?.trim()).toBe('9 Nov');
    expect(root.querySelectorAll('tbody tr').item(2).textContent).toContain('Not sent yet');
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

    expect(companies(root)).toEqual(['Company A', 'Company B', 'Company E']);
    expect(filterButton(root, 'All').querySelector('.count')?.textContent).toBe('3');
    expect(filterButton(root, 'Offer').querySelector('.count')?.textContent).toBe('0');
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

    row(root, 'Company D').querySelector<HTMLElement>('.updated')!.click();
    await fixture.whenStable();

    expect(aside()).toBe('Company D');
    expect(row(root, 'Company D').querySelector('button')?.getAttribute('aria-current')).toBe('true');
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
});
