import { TestBed } from '@angular/core/testing';
import { MoreTemplatesCard } from './more-templates-card';

describe('MoreTemplatesCard', () => {
  it('says more templates are coming, with nothing to press', async () => {
    const fixture = TestBed.createComponent(MoreTemplatesCard);
    await fixture.whenStable();
    const root = fixture.nativeElement as HTMLElement;
    expect(root.querySelector('h2')!.textContent).toContain('More templates');
    expect(root.textContent).toContain('Coming soon.');
    expect(root.querySelector('a, button')).toBeNull();
  });
});
