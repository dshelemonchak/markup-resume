import { TestBed } from '@angular/core/testing';
import { newItem } from '../../resume-draft/resume-draft-list';
import { EducationEditor } from './education-editor';

describe('EducationEditor', () => {
  it('adds, removes, undoes and moves schools with their degrees', async () => {
    const degrees = [newItem({ degreeName: 'MSc', fromDate: 'September 2014', toDate: null })];
    const fixture = TestBed.createComponent(EducationEditor);
    fixture.componentRef.setInput('schools', [
      newItem({ name: 'First', degrees }),
      newItem({ name: 'Second', degrees: [] }),
    ]);
    await fixture.whenStable();
    const root = fixture.nativeElement as HTMLElement;
    document.body.append(root);
    const names = () =>
      fixture.componentInstance
        .schools()
        .filter((item) => !item.removed)
        .map((item) => item.value.name);
    const click = async (element: Element) => {
      (element as HTMLElement).click();
      await fixture.whenStable();
    };
    const button = (text: string) =>
      [...root.querySelectorAll('button')].find((el) => el.textContent.trim() === text)!;

    await click(button('Add school'));
    expect(names()).toEqual(['First', 'Second', '']);
    await click(root.querySelector('[aria-label="Remove school First"]')!);
    expect(names()).toEqual(['Second', '']);
    expect(root.textContent).toContain('School removed');
    await click(button('Undo'));
    expect(fixture.componentInstance.schools()[0]!.value.degrees).toEqual(degrees);
    await click(root.querySelector('[aria-label="More actions for school First"]')!);
    await click(button('Move down'));

    expect(names()).toEqual(['Second', 'First', '']);
    root.remove();
  });
});
