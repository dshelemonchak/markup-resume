import { TestBed } from '@angular/core/testing';
import { ChipInput } from './chip-input';

describe('ChipInput', () => {
  it('edits its text in place, asterisks included, and asks to be removed', async () => {
    const fixture = TestBed.createComponent(ChipInput);
    fixture.componentRef.setInput('value', '**Angular**');
    fixture.componentRef.setInput('label', 'Skill: Angular');
    fixture.componentRef.setInput('removeLabel', 'Remove skill Angular');
    await fixture.whenStable();
    const root = fixture.nativeElement as HTMLElement;
    const input = root.querySelector('input')!;
    let removals = 0;
    fixture.componentInstance.removed.subscribe(() => removals++);

    expect(input.value).toBe('**Angular**');
    expect(input.size).toBe(11);
    input.value = 'RxJS';
    input.dispatchEvent(new Event('input'));
    await fixture.whenStable();
    expect(fixture.componentInstance.value()).toBe('RxJS');
    expect(input.size).toBe(4);

    root.querySelector<HTMLElement>('[aria-label="Remove skill Angular"]')!.click();
    expect(removals).toBe(1);
  });
});
