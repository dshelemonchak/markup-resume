import { TestBed } from '@angular/core/testing';
import { type DraftList, newItem } from '../../../layout/resume-draft/resume-draft-list';
import { StringList } from './string-list';

describe('StringList', () => {
  async function render() {
    const fixture = TestBed.createComponent(StringList);
    fixture.componentRef.setInput('items', [newItem('one'), newItem('two')]);
    fixture.componentRef.setInput('itemName', 'Paragraph');
    fixture.componentRef.setInput('addLabel', 'Add paragraph');
    fixture.componentRef.setInput('removedMessage', 'Paragraph removed');
    await fixture.whenStable();
    const root = fixture.nativeElement as HTMLElement;
    document.body.append(root);
    let items: DraftList<string> = fixture.componentInstance.items();
    fixture.componentInstance.items.subscribe((next) => (items = next));
    const click = async (element: Element | null) => {
      (element as HTMLElement).click();
      await fixture.whenStable();
    };
    const button = (text: string, within: Element = root) =>
      [...within.querySelectorAll('button')].find((el) => el.textContent.trim() === text)!;
    const row = (number: number) => root.querySelectorAll('.row')[number - 1]!;
    const fields = () => [...root.querySelectorAll('textarea')];
    const values = () => items.filter((item) => !item.removed).map((item) => item.value);
    return { root, click, button, row, fields, values };
  }

  afterEach(() => {
    document.body.innerHTML = '';
  });

  it('adds an empty item and focuses it', async () => {
    const { click, button, fields, values } = await render();

    await click(button('Add paragraph'));

    expect(values()).toEqual(['one', 'two', '']);
    expect(document.activeElement).toBe(fields()[2]);
  });

  it('replaces a removed item with Undo and moves focus there and back', async () => {
    const { root, click, button, fields, values } = await render();

    await click(root.querySelector('[aria-label="Remove Paragraph 1"]'));
    expect(values()).toEqual(['two']);
    expect(root.textContent).toContain('Paragraph removed');
    expect(document.activeElement).toBe(button('Undo'));

    await click(button('Undo'));
    expect(values()).toEqual(['one', 'two']);
    expect(document.activeElement).toBe(fields()[0]);
  });

  it('moves an item from its menu and disables the moves past the ends', async () => {
    const { root, click, button, row, values } = await render();
    const toggle = () => root.querySelector('[aria-label="More actions for Paragraph 1"]');

    await click(toggle());
    expect(button('Move up', row(1)).disabled).toBe(true);
    expect(button('Move down', row(1)).disabled).toBe(false);
    expect(button('Move down', row(2)).disabled).toBe(true);
    await click(button('Move down', row(1)));

    expect(values()).toEqual(['two', 'one']);
    expect(document.activeElement).toBe(root.querySelector('[aria-label="More actions for Paragraph 2"]'));
  });

  it('deletes from the menu', async () => {
    const { root, click, button, row, values } = await render();

    await click(root.querySelector('[aria-label="More actions for Paragraph 2"]'));
    await click(button('Delete', row(2)));

    expect(values()).toEqual(['one']);
    expect(document.activeElement).toBe(button('Undo'));
  });
});
