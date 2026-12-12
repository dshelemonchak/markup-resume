import { TestBed, type ComponentFixture } from '@angular/core/testing';
import { Applications } from './applications';

function companies(root: HTMLElement): string[] {
  return [...root.querySelectorAll('tbody .company')].map((cell) => cell.textContent?.trim() ?? '');
}

function filterButton(root: HTMLElement, label: string): HTMLButtonElement {
  const button = [...root.querySelectorAll<HTMLButtonElement>('.filter')].find((candidate) =>
    candidate.textContent?.trim().startsWith(label),
  );
  if (!button) {
    throw new Error(`No filter "${label}"`);
  }
  return button;
}

async function search(fixture: ComponentFixture<Applications>, text: string): Promise<void> {
  const input = (fixture.nativeElement as HTMLElement).querySelector<HTMLInputElement>(
    '#applications-search',
  )!;
  input.value = text;
  input.dispatchEvent(new Event('input'));
  await fixture.whenStable();
}

describe('Applications', () => {
  let fixture: ComponentFixture<Applications>;
  let root: HTMLElement;

  beforeEach(async () => {
    fixture = TestBed.createComponent(Applications);
    root = fixture.nativeElement as HTMLElement;
    await fixture.whenStable();
  });

  it('lists every application with its status, the revision sent and the date', () => {
    expect(companies(root)).toHaveLength(7);
    const first = root.querySelector('tbody tr')!;
    expect(first.querySelector('.status')?.textContent?.trim()).toBe('Interview');
    expect(first.querySelector('.revision')?.textContent?.trim()).toBe('angular-senior@7');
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
});
