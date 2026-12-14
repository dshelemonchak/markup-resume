import { TestBed } from '@angular/core/testing';
import type { ResumeTag } from '../resume-list-item';
import { TagDot } from './tag-dot';

async function dotClass(tag: ResumeTag | null) {
  const fixture = TestBed.createComponent(TagDot);
  fixture.componentRef.setInput('tag', tag);
  await fixture.whenStable();
  const dot = (fixture.nativeElement as HTMLElement).querySelector('.dot')!;
  return { classes: dot.classList, hidden: dot.getAttribute('aria-hidden') };
}

describe('TagDot', () => {
  it.each([
    ['java', 'tag-java'],
    ['angular', 'tag-angular'],
    [null, 'tag-none'],
  ] as const)('shows %s as %s, hidden from assistive technology', async (tag, expected) => {
    const { classes, hidden } = await dotClass(tag);
    expect(classes.contains(expected)).toBe(true);
    expect(hidden).toBe('true');
  });
});
