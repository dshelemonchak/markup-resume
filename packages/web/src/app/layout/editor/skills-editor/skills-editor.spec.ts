import { TestBed } from '@angular/core/testing';
import type { SkillGroup } from '../../resume-content/resume-content';
import { toDraft, type Drafted } from '../../resume-draft/resume-draft-content';
import { RESUME_CONTENT_FIXTURE } from '../../resume-content/resume-content.fixture';
import type { DraftList } from '../../resume-draft/resume-draft-list';
import { SkillsEditor } from './skills-editor';

describe('SkillsEditor', () => {
  async function render() {
    const content = {
      ...RESUME_CONTENT_FIXTURE,
      sections: [
        {
          type: 'skills' as const,
          title: 'Skills',
          items: [
            { heading: 'Frontend', skills: ['**Angular**', 'RxJS'] },
            { heading: 'Backend', skills: ['REST'] },
          ],
        },
      ],
    };
    const draft = toDraft(content);
    const section = draft.sections[0]!.value;
    const fixture = TestBed.createComponent(SkillsEditor);
    fixture.componentRef.setInput('groups', section.type === 'skills' ? section.items : []);
    await fixture.whenStable();
    const root = fixture.nativeElement as HTMLElement;
    document.body.append(root);
    let groups: DraftList<Drafted<SkillGroup>> = fixture.componentInstance.groups();
    fixture.componentInstance.groups.subscribe((next) => (groups = next));
    const saved = () =>
      groups
        .filter((group) => !group.removed)
        .map(({ value }) => ({
          heading: value.heading,
          skills: value.skills.filter((skill) => !skill.removed).map((skill) => skill.value),
        }));
    const click = async (element: Element | null) => {
      (element as HTMLElement).click();
      await fixture.whenStable();
    };
    const labelled = (label: string) => root.querySelector<HTMLElement>(`[aria-label="${label}"]`);
    const button = (text: string, within: Element = root) =>
      [...within.querySelectorAll('button')].find((el) => el.textContent.trim() === text)!;
    const headings = () => [...root.querySelectorAll<HTMLInputElement>('.title-field input')];
    return { root, click, labelled, button, headings, saved, draft };
  }

  afterEach(() => {
    document.body.innerHTML = '';
  });

  it('adds a skill and focuses it', async () => {
    const { click, button, labelled, saved } = await render();

    await click(button('Skill'));

    expect(saved()[0]!.skills).toEqual(['**Angular**', 'RxJS', '']);
    expect(document.activeElement).toBe(labelled('Skill: 3'));
  });

  it('moves focus to a neighbour when a skill is removed, then to the add button', async () => {
    const { click, button, labelled, saved } = await render();

    await click(labelled('Remove skill Angular'));
    expect(document.activeElement).toBe(labelled('Skill: RxJS'));

    await click(labelled('Remove skill RxJS'));
    expect(saved()[0]!.skills).toEqual([]);
    expect(document.activeElement).toBe(button('Skill'));
  });

  it('adds a group and focuses its heading', async () => {
    const { click, button, headings, saved } = await render();

    await click(button('Add skill group'));

    expect(saved()[2]).toEqual({ heading: '', skills: [] });
    expect(document.activeElement).toBe(headings()[2]);
  });

  it('removes a group and undoes it', async () => {
    const { root, click, button, labelled, headings, saved } = await render();

    await click(labelled('Remove group Frontend'));
    expect(saved().map((group) => group.heading)).toEqual(['Backend']);
    expect(root.textContent).toContain('Skill group removed');
    expect(document.activeElement).toBe(button('Undo'));

    await click(button('Undo'));
    expect(saved()[0]).toEqual({ heading: 'Frontend', skills: ['**Angular**', 'RxJS'] });
    expect(document.activeElement).toBe(headings()[0]);
  });

  it('moves a group from its menu', async () => {
    const { click, button, labelled, saved } = await render();

    await click(labelled('More actions for group Frontend'));
    await click(button('Move down'));

    expect(saved().map((group) => group.heading)).toEqual(['Backend', 'Frontend']);
    expect(document.activeElement).toBe(labelled('More actions for group Frontend'));
  });
});
