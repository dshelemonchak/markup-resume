import { TestBed } from '@angular/core/testing';
import type { ResumeListItem } from '../resume-list-item';
import { Sidebar } from './sidebar';

const ITEMS: readonly ResumeListItem[] = [
  { slug: 'a', title: 'Pinned one', subtitle: 'a', status: 'valid', pinned: true, tags: ['angular'] },
  { slug: 'b', title: 'Other one', subtitle: 'b', status: 'valid', pinned: false, tags: ['angular', 'java'] },
  { slug: 'c', title: 'Other two', subtitle: 'c', status: 'not-exported', pinned: false, tags: [] },
];

async function render(items: readonly ResumeListItem[], selectedSlug: string | null = null) {
  const fixture = TestBed.createComponent(Sidebar);
  fixture.componentRef.setInput('items', items);
  fixture.componentRef.setInput('selectedSlug', selectedSlug);
  await fixture.whenStable();
  return { fixture, root: fixture.nativeElement as HTMLElement };
}

const titles = (root: HTMLElement, groupId: string) =>
  [...root.querySelectorAll(`[aria-labelledby="${groupId}"] .title`)].map((el) => el.textContent);

describe('Sidebar', () => {
  it('renders as a named aside on glass', async () => {
    const { root } = await render(ITEMS);
    expect(root.querySelector('aside')!.getAttribute('aria-label')).toBe('CVs');
    expect(root.querySelector('aside > mr-glass-panel.sidebar-glass')).not.toBeNull();
  });

  it('splits CVs into pinned and all others', async () => {
    const { root } = await render(ITEMS);
    expect(titles(root, 'sidebar-pinned')).toEqual(['Pinned one']);
    expect(titles(root, 'sidebar-all')).toEqual(['Other one', 'Other two']);
  });

  it('filters both groups by one tag, and clears the filter with All', async () => {
    const { fixture, root } = await render(ITEMS);
    const chip = (name: string) =>
      [...root.querySelectorAll<HTMLButtonElement>('mr-tag-filter button')].find(
        (button) => button.textContent.trim() === name,
      )!;
    expect([...root.querySelectorAll('mr-tag-filter button')].map((b) => b.textContent.trim())).toEqual([
      'All',
      'angular',
      'java',
    ]);
    chip('java').click();
    await fixture.whenStable();
    expect(titles(root, 'sidebar-all')).toEqual(['Other one']);
    expect(root.querySelector('#sidebar-pinned')).toBeNull();
    chip('All').click();
    await fixture.whenStable();
    expect(titles(root, 'sidebar-all')).toEqual(['Other one', 'Other two']);
  });

  it('falls back to All when the chosen tag leaves the list, and hides the chips without tags', async () => {
    const { fixture, root } = await render(ITEMS);
    root.querySelectorAll<HTMLButtonElement>('mr-tag-filter button')[2]!.click();
    fixture.componentRef.setInput(
      'items',
      ITEMS.map((item) => ({ ...item, tags: [] })),
    );
    await fixture.whenStable();
    expect(titles(root, 'sidebar-all')).toEqual(['Other one', 'Other two']);
    expect(root.querySelector('mr-tag-filter')).toBeNull();
  });

  it('says why the list is empty', async () => {
    const { fixture, root } = await render([]);
    const empty = () => root.querySelector('.empty')!.textContent.trim();
    expect(empty()).toBe('No CVs yet');
    for (const [state, text] of [
      ['loading', 'Loading…'],
      ['unreachable', 'Server not reachable'],
    ] as const) {
      fixture.componentRef.setInput('listState', state);
      await fixture.whenStable();
      expect(empty()).toBe(text);
    }
  });

  it('hides the pinned group when nothing is pinned', async () => {
    const { root } = await render(ITEMS.filter((item) => !item.pinned));
    expect(root.querySelector('[aria-labelledby="sidebar-pinned"]')).toBeNull();
  });

  it('marks the selected CV and re-emits selection', async () => {
    const { fixture, root } = await render(ITEMS, 'b');
    expect(root.querySelector('[aria-current="true"] .title')?.textContent).toBe('Other one');

    const emitted: string[] = [];
    fixture.componentInstance.selectResume.subscribe((id) => emitted.push(id));
    root.querySelectorAll<HTMLButtonElement>('mr-sidebar-item .item-main button')[2]!.click();
    expect(emitted).toEqual(['c']);
  });

  it.each([
    ['sidebar-pinned', 'a'],
    ['sidebar-all', 'b'],
  ])('forwards a pin toggle from %s with the correct slug', async (group, slug) => {
    const { fixture, root } = await render(ITEMS, 'c');
    const emitted: string[] = [];
    const selected = vi.fn();
    fixture.componentInstance.togglePinResume.subscribe((value) => emitted.push(value));
    fixture.componentInstance.selectResume.subscribe(selected);

    root.querySelector<HTMLButtonElement>(`[aria-labelledby="${group}"] .item-menu-btn`)!.click();
    await fixture.whenStable();
    document.body.querySelector<HTMLButtonElement>('.dropdown-menu.show button')!.click();
    await fixture.whenStable();

    expect(emitted).toEqual([slug]);
    expect(selected).not.toHaveBeenCalled();
  });
});
