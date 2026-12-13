import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { GlassPanel, type GlassPanelElement, type GlassPanelVariant } from './glass-panel';

@Component({
  imports: [GlassPanel],
  template: `<mr-glass-panel [element]="element()" [variant]="variant()" label="CVs">
    <p class="content">sidebar</p>
  </mr-glass-panel>`,
})
class Host {
  readonly element = signal<GlassPanelElement>('aside');
  readonly variant = signal<GlassPanelVariant>('panel');
}

async function render() {
  const fixture = TestBed.createComponent(Host);
  await fixture.whenStable();
  const surface = () => (fixture.nativeElement as HTMLElement).querySelector<HTMLElement>('.glass-panel')!;
  return { fixture, surface };
}

describe('GlassPanel', () => {
  it('draws the surface as the element asked for, named, around the content', async () => {
    const { surface } = await render();
    expect(surface().tagName).toBe('ASIDE');
    expect(surface().getAttribute('aria-label')).toBe('CVs');
    expect(surface().querySelector('.content')?.textContent).toBe('sidebar');
  });

  it('keeps the content when the element changes', async () => {
    const { fixture, surface } = await render();
    fixture.componentInstance.element.set('header');
    await fixture.whenStable();
    expect(surface().tagName).toBe('HEADER');
    expect(surface().querySelector('.content')?.textContent).toBe('sidebar');
  });

  it('applies and removes the compact variant', async () => {
    const { fixture, surface } = await render();
    expect(surface().classList).not.toContain('compact');
    fixture.componentInstance.variant.set('compact');
    await fixture.whenStable();
    expect(surface().classList).toContain('compact');
  });
});
