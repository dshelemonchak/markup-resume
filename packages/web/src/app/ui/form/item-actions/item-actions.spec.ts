import { TestBed } from '@angular/core/testing';
import { ItemActions } from './item-actions';

describe('ItemActions', () => {
  it('names its controls after the item and reports moves and removal', async () => {
    const fixture = TestBed.createComponent(ItemActions);
    fixture.componentRef.setInput('name', 'group Frontend');
    fixture.componentRef.setInput('first', true);
    await fixture.whenStable();
    const root = fixture.nativeElement as HTMLElement;
    const moves: number[] = [];
    let removals = 0;
    fixture.componentInstance.moved.subscribe((step) => moves.push(step));
    fixture.componentInstance.removed.subscribe(() => removals++);
    const click = async (element: Element) => {
      (element as HTMLElement).click();
      await fixture.whenStable();
    };
    const button = (text: string) =>
      [...root.querySelectorAll('button')].find((el) => el.textContent.trim() === text)!;

    await click(root.querySelector('[aria-label="More actions for group Frontend"]')!);
    expect(button('Move up').disabled).toBe(true);
    await click(button('Move down'));
    await click(root.querySelector('[aria-label="Remove group Frontend"]')!);

    expect(moves).toEqual([1]);
    expect(removals).toBe(1);
  });

  it('marks Remove as left to the menu on touch screens', async () => {
    const fixture = TestBed.createComponent(ItemActions);
    fixture.componentRef.setInput('name', 'Paragraph 1');
    fixture.componentRef.setInput('menuOnlyOnTouch', true);
    await fixture.whenStable();
    const root = fixture.nativeElement as HTMLElement;
    expect(root.querySelector('.remove')!.classList).toContain('menu-only');
  });
});
