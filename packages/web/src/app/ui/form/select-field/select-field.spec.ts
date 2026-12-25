import { TestBed } from '@angular/core/testing';
import { SelectField } from './select-field';

describe('SelectField', () => {
  it('labels the select, marks the value and emits the choice', async () => {
    const fixture = TestBed.createComponent(SelectField);
    fixture.componentRef.setInput('label', 'Template');
    fixture.componentRef.setInput('options', [
      { value: 'a', label: 'A' },
      { value: 'b', label: 'B' },
    ]);
    fixture.componentRef.setInput('value', 'b');
    await fixture.whenStable();
    const root = fixture.nativeElement as HTMLElement;
    const select = root.querySelector('select')!;

    expect(root.querySelector('label')!.htmlFor).toBe(select.id);
    expect(select.value).toBe('b');

    select.value = 'a';
    select.dispatchEvent(new Event('change'));
    expect(fixture.componentInstance.value()).toBe('a');
  });
});
