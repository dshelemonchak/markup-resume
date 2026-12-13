import { TestBed } from '@angular/core/testing';
import { Segmented } from './segmented';

describe('Segmented', () => {
  it('names its group of segments', async () => {
    const fixture = TestBed.createComponent(Segmented);
    fixture.componentRef.setInput('label', 'Zoom');
    await fixture.whenStable();
    const group = (fixture.nativeElement as HTMLElement).querySelector('[role="group"]');
    expect(group?.getAttribute('aria-label')).toBe('Zoom');
  });
});
