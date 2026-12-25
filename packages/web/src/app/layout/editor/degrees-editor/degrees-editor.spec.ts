import { TestBed } from '@angular/core/testing';
import { newItem } from '../../resume-draft/resume-draft-list';
import { DegreesEditor } from './degrees-editor';

describe('DegreesEditor', () => {
  it('edits dates, adds, removes, undoes and moves degrees', async () => {
    const fixture = TestBed.createComponent(DegreesEditor);
    fixture.componentRef.setInput('degrees', [
      newItem({ degreeName: 'MSc', fromDate: 'September 2014', toDate: 'June 2016' }),
      newItem({ degreeName: 'BSc', fromDate: 'September 2010', toDate: 'June 2014' }),
    ]);
    await fixture.whenStable();
    const root = fixture.nativeElement as HTMLElement;
    document.body.append(root);
    const degrees = () =>
      fixture.componentInstance
        .degrees()
        .filter((item) => !item.removed)
        .map((item) => item.value);
    const click = async (element: Element) => {
      (element as HTMLElement).click();
      await fixture.whenStable();
    };
    const button = (text: string) =>
      [...root.querySelectorAll('button')].find((el) => el.textContent.trim() === text)!;

    const to = root.querySelectorAll<HTMLInputElement>('mr-date-range input')[1]!;
    to.value = '07.2016';
    to.dispatchEvent(new Event('input'));
    await fixture.whenStable();
    expect(degrees()[0]!.toDate).toBe('July 2016');

    await click(button('Add degree'));
    expect(degrees()[2]).toEqual({ degreeName: '', fromDate: '', toDate: null });
    await click(root.querySelector('[aria-label="Remove degree MSc"]')!);
    expect(degrees().map((degree) => degree.degreeName)).toEqual(['BSc', '']);
    await click(button('Undo'));
    await click(root.querySelector('[aria-label="More actions for degree MSc"]')!);
    await click(button('Move down'));

    expect(degrees().map((degree) => degree.degreeName)).toEqual(['BSc', 'MSc', '']);
    root.remove();
  });
});
