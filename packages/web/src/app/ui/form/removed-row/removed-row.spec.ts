import { TestBed } from '@angular/core/testing';
import { RemovedRow } from './removed-row';

describe('RemovedRow', () => {
  it('names what was removed and asks to undo', async () => {
    const fixture = TestBed.createComponent(RemovedRow);
    fixture.componentRef.setInput('message', 'Paragraph removed');
    let undone = 0;
    fixture.componentInstance.undo.subscribe(() => (undone += 1));
    await fixture.whenStable();
    const root = fixture.nativeElement as HTMLElement;

    expect(root.querySelector('[role="group"]')!.getAttribute('aria-label')).toBe('Paragraph removed');
    root.querySelector('button')!.click();
    expect(undone).toBe(1);
  });
});
