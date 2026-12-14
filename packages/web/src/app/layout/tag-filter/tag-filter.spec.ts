import { TestBed } from '@angular/core/testing';
import type { ResumeTag } from '../resume-list-item';
import { TagFilter } from './tag-filter';

async function render(selected: ResumeTag | null) {
  const fixture = TestBed.createComponent(TagFilter);
  fixture.componentRef.setInput('tags', ['angular', 'java']);
  fixture.componentRef.setInput('selected', selected);
  await fixture.whenStable();
  const root = fixture.nativeElement as HTMLElement;
  return { fixture, root, buttons: [...root.querySelectorAll<HTMLButtonElement>('button')] };
}

describe('TagFilter', () => {
  it('is a named group of All and one chip per tag, the chosen one pressed', async () => {
    const { root, buttons } = await render('java');
    expect(root.querySelector('[role="group"]')!.getAttribute('aria-label')).toBe('Filter by tag');
    expect(buttons.map((button) => button.textContent.trim())).toEqual(['All', 'angular', 'java']);
    expect(buttons.map((button) => button.getAttribute('aria-pressed'))).toEqual(['false', 'false', 'true']);
  });

  it('presses All when nothing is chosen', async () => {
    const { buttons } = await render(null);
    expect(buttons[0]!.getAttribute('aria-pressed')).toBe('true');
  });

  it('emits the tag of a chip, and null for All', async () => {
    const { fixture, buttons } = await render(null);
    const emitted: (ResumeTag | null)[] = [];
    fixture.componentInstance.selectTag.subscribe((tag) => emitted.push(tag));
    buttons[2]!.click();
    buttons[0]!.click();
    expect(emitted).toEqual(['java', null]);
  });
});
