import { TestBed } from '@angular/core/testing';
import { RESUME_CONTENT_FIXTURE } from '../../resume-content/resume-content.fixture';
import type { Experience, Projects } from '../../resume-content/resume-content';
import { toDraft } from '../../resume-draft/resume-draft-content';
import { EmployersEditor } from './employers-editor';

async function render(sectionType: 'experience' | 'projects') {
  const section = toDraft(RESUME_CONTENT_FIXTURE).sections.find((item) => item.value.type === sectionType)!
    .value as ReturnType<typeof toDraft>['sections'][number]['value'] & {
    type: (Experience | Projects)['type'];
  };
  const fixture = TestBed.createComponent(EmployersEditor);
  fixture.componentRef.setInput('sectionType', sectionType);
  fixture.componentRef.setInput('employers', section.items);
  await fixture.whenStable();
  const root = fixture.nativeElement as HTMLElement;
  document.body.append(root);
  const click = async (element: Element) => {
    (element as HTMLElement).click();
    await fixture.whenStable();
  };
  const button = (text: string) =>
    [...root.querySelectorAll('button')].find((el) => el.textContent.trim() === text)!;
  const byLabel = (label: string) => root.querySelector(`[aria-label="${label}"]`)!;
  const expanded = () =>
    [...root.querySelectorAll('.toggle button')].map((el) => el.getAttribute('aria-expanded'));
  const type = async (label: string, value: string) => {
    const id = [...root.querySelectorAll('label')].find((el) => el.textContent === label)!.htmlFor;
    const field = root.querySelector<HTMLInputElement>(`#${id}`)!;
    field.value = value;
    field.dispatchEvent(new Event('input'));
    await fixture.whenStable();
  };
  return { fixture, root, click, button, byLabel, expanded, type };
}

describe('EmployersEditor', () => {
  it('opens the first items, keeps collapse through moves and removals, and focuses new ones', async () => {
    const { fixture, root, click, button, byLabel, expanded } = await render('experience');
    expect(expanded()).toEqual(['true', 'true', 'false']);
    expect(root.textContent).toContain('03.2019 – 04.2021 · 2 achievements');

    await click(button('Add employer'));
    expect(expanded().at(-1)).toBe('true');
    expect((document.activeElement as HTMLInputElement).placeholder).toBe('Company');

    await click(byLabel('Collapse employer Northwind Logistics - remote'));
    expect(root.textContent).toContain('03.2019 – present · 2 projects');
    await click(byLabel('More actions for employer Northwind Logistics - remote'));
    await click(button('Move down'));
    await click(byLabel('Remove employer Northwind Logistics - remote'));
    await click(button('Undo'));

    expect(fixture.componentInstance.employers()[1]!.value.name).toBe('Northwind Logistics - remote');
    expect(expanded()).toEqual(['true', 'false', 'true', 'false']);
    expect(document.activeElement!.textContent).toContain('Northwind Logistics - remote');
    root.remove();
  });

  it('copies the dates of an own project into its roles, on edit and on adding a role', async () => {
    const { fixture, root, click, button, type } = await render('projects');
    expect(root.querySelectorAll('mr-date-range')).toHaveLength(1);
    expect(root.querySelector('input')!.placeholder).toBe('Project name, link');

    await type('From date', '01.2025');
    await click(button('Add role'));

    const [employer] = fixture.componentInstance.employers();
    expect(employer!.value.projects.map((project) => [project.value.fromDate, project.value.toDate])).toEqual(
      [
        ['January 2025', null],
        ['January 2025', null],
      ],
    );
    root.remove();
  });
});
