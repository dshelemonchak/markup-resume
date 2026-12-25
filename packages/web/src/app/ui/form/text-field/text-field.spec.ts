import { TestBed } from '@angular/core/testing';
import { TextField } from './text-field';

describe('TextField', () => {
  async function render(inputs: Record<string, unknown>) {
    const fixture = TestBed.createComponent(TextField);
    for (const [name, value] of Object.entries({ label: 'Name', ...inputs })) {
      fixture.componentRef.setInput(name, value);
    }
    await fixture.whenStable();
    return { fixture, root: fixture.nativeElement as HTMLElement };
  }

  it('labels an input and emits what is typed', async () => {
    const { fixture, root } = await render({ value: 'Alex' });
    const field = root.querySelector('input')!;
    expect(root.querySelector('label')!.htmlFor).toBe(field.id);
    expect(field.value).toBe('Alex');

    field.value = 'Sam';
    field.dispatchEvent(new Event('input'));
    expect(fixture.componentInstance.value()).toBe('Sam');
  });

  it('is a textarea when multiline, and ties an error to it', async () => {
    const { root } = await render({ multiline: true, error: 'Required' });
    const area = root.querySelector('textarea')!;

    expect(area.getAttribute('aria-invalid')).toBe('true');
    expect(root.querySelector(`#${area.getAttribute('aria-describedby')}`)!.textContent).toBe('Required');
  });
});
