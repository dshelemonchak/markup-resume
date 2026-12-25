import { TestBed } from '@angular/core/testing';
import { ConflictNotice } from './conflict-notice';

describe('ConflictNotice', () => {
  async function render(author: 'claude' | 'user' | null) {
    const fixture = TestBed.createComponent(ConflictNotice);
    fixture.componentRef.setInput('revision', 10);
    fixture.componentRef.setInput('author', author);
    await fixture.whenStable();
    return { fixture, root: fixture.nativeElement as HTMLElement };
  }

  it('names Claude only when Claude wrote the revision', async () => {
    expect((await render('claude')).root.textContent).toContain('Claude saved @10 while you edited.');
    expect((await render('user')).root.textContent).not.toContain('Claude');
    expect((await render(null)).root.textContent).toContain('@10 was saved while you edited.');
  });

  it('offers to reload or keep editing', async () => {
    const { fixture, root } = await render('claude');
    const chosen: string[] = [];
    fixture.componentInstance.reload.subscribe(() => chosen.push('reload'));
    fixture.componentInstance.keep.subscribe(() => chosen.push('keep'));
    const [reload, keep] = root.querySelectorAll('button');
    reload!.click();
    keep!.click();
    expect(chosen).toEqual(['reload', 'keep']);
  });
});
