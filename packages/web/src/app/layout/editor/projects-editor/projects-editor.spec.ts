import { TestBed } from '@angular/core/testing';
import { newItem } from '../../resume-draft/resume-draft-list';
import { ProjectsEditor } from './projects-editor';

describe('ProjectsEditor', () => {
  it('adds, removes and undoes projects, and clears the domain to null', async () => {
    const fixture = TestBed.createComponent(ProjectsEditor);
    fixture.componentRef.setInput('sectionType', 'experience');
    fixture.componentRef.setInput('employer', { fromDate: 'May 2020', toDate: null });
    fixture.componentRef.setInput('projects', [
      newItem({ role: 'Lead', domain: 'Retail', fromDate: '', toDate: null, achievements: [] }),
    ]);
    await fixture.whenStable();
    const root = fixture.nativeElement as HTMLElement;
    const click = async (element: Element) => {
      (element as HTMLElement).click();
      await fixture.whenStable();
    };
    const button = (text: string) =>
      [...root.querySelectorAll('button')].find((el) => el.textContent.trim() === text)!;

    const domain = root.querySelectorAll('input')[1]!;
    domain.value = '';
    domain.dispatchEvent(new Event('input'));
    await click(button('Add achievement'));
    await click(button('Add project'));
    await click(root.querySelector('[aria-label="Remove project Lead"]')!);
    expect(root.textContent).toContain('Project removed');
    await click(button('Undo'));

    const [first, added] = fixture.componentInstance.projects();
    expect(first!.value.domain).toBeNull();
    expect(first!.value.achievements).toHaveLength(1);
    expect(added!.value.fromDate).toBe('');
  });
});
