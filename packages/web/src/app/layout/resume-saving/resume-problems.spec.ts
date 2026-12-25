import { toDraft } from '../resume-draft/resume-draft-content';
import { RESUME_CONTENT_FIXTURE } from '../resume-content/resume-content.fixture';
import { newItem, removeItem, replaceItemValue } from '../resume-draft/resume-draft-list';
import { openProblems, resolveProblems } from './resume-problems';
import type { Experience } from '../resume-content/resume-content';
import type { Drafted } from '../resume-draft/resume-draft-content';

const problem = (path: string | null, code = 'required') => ({ path, code, message: `${path} ${code}` });

describe('resume problems', () => {
  function experience() {
    const draft = toDraft(RESUME_CONTENT_FIXTURE);
    const index = draft.sections.findIndex((item) => item.value.type === 'experience');
    const section = draft.sections[index]!.value as Drafted<Experience>;
    const employer = section.items[0]!;
    const [first, second] = employer.value.projects;
    const removed = { ...newItem({ ...first!.value, role: 'Gone' }), removed: true };
    const blankRole = { ...second!.value, role: '' };
    const items = [
      { ...newItem(employer.value), removed: true },
      {
        ...employer,
        value: {
          ...employer.value,
          projects: [removed, first!, { ...second!, value: blankRole }],
        },
      },
    ];
    const sections = replaceItemValue(draft.sections, draft.sections[index]!.key, { ...section, items });
    return {
      draft: { ...draft, sections },
      index,
      sectionKey: draft.sections[index]!.key,
      employer,
      second: second!,
    };
  }

  it('indexes the JSON as sent, past removed rows', () => {
    const { draft, index, sectionKey, employer, second } = experience();

    const { fields, message } = resolveProblems(draft, [
      problem(`sections[${index}].items[0].projects[1].role`),
    ]);

    expect(message).toBeNull();
    expect(fields).toEqual([
      expect.objectContaining({
        key: second.key,
        field: 'role',
        section: sectionKey,
        trail: [sectionKey, employer.key, second.key],
        label: 'role',
        sent: '',
      }),
    ]);
  });

  it('skips the blank strings that were not sent', () => {
    const draft = toDraft(RESUME_CONTENT_FIXTURE);
    const summary = draft.sections[0]!.value as Drafted<{
      type: 'summary';
      title: string;
      paragraphs: string[];
    }>;
    const paragraphs = [newItem(' '), ...summary.paragraphs];
    const sections = replaceItemValue(draft.sections, draft.sections[0]!.key, { ...summary, paragraphs });

    const { fields } = resolveProblems({ ...draft, sections }, [problem('sections[0].paragraphs[0]')]);

    expect(fields[0]!.key).toBe(summary.paragraphs[0]!.key);
  });

  it('closes a problem once its field changes or its row is removed', () => {
    const { draft } = experience();
    const contact = draft.person.contacts[1]!;
    const { fields } = resolveProblems(draft, [problem('title'), problem('person.contacts[1].label')]);
    const contacts = removeItem(draft.person.contacts, contact.key);

    expect(openProblems(draft, fields)).toHaveLength(2);
    expect(openProblems({ ...draft, title: 'New' }, fields).map((open) => open.key)).toEqual([contact.key]);
    expect(openProblems({ ...draft, person: { ...draft.person, contacts } }, fields)).toHaveLength(1);
  });

  it('moves a hidden own-project date onto the project', () => {
    const draft = toDraft(RESUME_CONTENT_FIXTURE);
    const index = draft.sections.findIndex((item) => item.value.type === 'projects');

    const { fields } = resolveProblems(draft, [
      problem(`sections[${index}].items[0].fromDate`),
      problem(`sections[${index}].items[0].projects[0].fromDate`),
    ]);

    expect(fields).toHaveLength(1);
    expect(fields[0]!.trail).toHaveLength(2);
  });

  it('closes a link error once the contact kind changes', () => {
    const draft = toDraft(RESUME_CONTENT_FIXTURE);
    const contact = draft.person.contacts[1]!;
    const { fields } = resolveProblems(draft, [problem('person.contacts[1].href', 'link-not-allowed')]);
    const withContact = (change: Partial<typeof contact.value>) => ({
      ...draft,
      person: {
        ...draft.person,
        contacts: replaceItemValue(draft.person.contacts, contact.key, { ...contact.value, ...change }),
      },
    });

    expect(openProblems(withContact({ label: 'New' }), fields)).toHaveLength(1);
    expect(openProblems(withContact({ href: 'https://example.org' }), fields)).toEqual([]);
    expect(openProblems(withContact({ kind: 'LOCATION' }), fields)).toEqual([]);
  });

  it('closes an unknown template once another one is chosen', () => {
    const draft = toDraft(RESUME_CONTENT_FIXTURE);
    const { fields } = resolveProblems(draft, [problem('template', 'unknown-template')]);

    expect(openProblems(draft, fields)).toHaveLength(1);
    expect(openProblems({ ...draft, template: 'modern' }, fields)).toEqual([]);
  });

  it('keeps what has no field as a form message', () => {
    const draft = toDraft(RESUME_CONTENT_FIXTURE);

    const { fields, message } = resolveProblems(draft, [
      problem(null, 'malformed'),
      problem('sections[99].title'),
    ]);

    expect(fields).toEqual([]);
    expect(message).toBe('null malformed');
  });
});
