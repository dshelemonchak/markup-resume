import { TestBed } from '@angular/core/testing';
import { Button, type ButtonVariant } from './button';

async function render(inputs: Partial<Record<keyof Button, unknown>> = {}) {
  const fixture = TestBed.createComponent(Button);
  for (const [name, value] of Object.entries(inputs)) {
    fixture.componentRef.setInput(name, value);
  }
  await fixture.whenStable();
  return (fixture.nativeElement as HTMLElement).querySelector('button')!;
}

describe('Button', () => {
  it('is a plain action button by default, never a form submit', async () => {
    const button = await render();
    expect(button.type).toBe('button');
    expect(button.className).toBe('btn btn-outline-secondary');
    expect(button.hasAttribute('aria-pressed')).toBe(false);
  });

  it.each<[ButtonVariant, string]>([
    ['primary', 'btn btn-primary'],
    ['ghost', 'btn btn-ghost'],
    ['link', 'btn btn-link'],
    ['chip', 'chip'],
    ['segment', 'segment'],
    ['plain', 'plain'],
  ])('looks like its variant: %s', async (variant, className) => {
    expect((await render({ variant })).className).toBe(className);
  });

  it('carries the name of an icon button, the state of a toggle and of a picked item', async () => {
    const button = await render({ label: 'Close', pressed: false, current: true, haspopup: 'dialog' });
    expect(button.getAttribute('aria-label')).toBe('Close');
    expect(button.getAttribute('aria-pressed')).toBe('false');
    expect(button.getAttribute('aria-current')).toBe('true');
    expect(button.getAttribute('aria-haspopup')).toBe('dialog');
  });

  it('can be disabled', async () => {
    expect((await render({ disabled: true })).disabled).toBe(true);
  });
});
