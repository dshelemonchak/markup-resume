import example from '../../../../../styles/templates/classic/example.json';
import type { ResumeContent } from '../resume-content/resume-content';
import { RESUME_CONTENT_FIXTURE } from '../resume-content/resume-content.fixture';
import { toContent, toDraft } from './resume-draft-content';
import { insertItem, removeItem } from '../../ui/form/draft-list';

const content: ResumeContent = {
  title: 'CV',
  template: 'classic',
  person: {
    name: 'Alex',
    headline: 'Engineer',
    contacts: [{ kind: 'LOCATION', label: 'Lisbon', href: 'https://example.com' }],
  },
  sections: [{ type: 'languages', title: 'Languages', items: ['English', 'German'] }],
};

describe('resume draft content', () => {
  it('keeps the fixture equal to the classic example', () => {
    expect(RESUME_CONTENT_FIXTURE).toEqual(example);
  });

  it('round-trips the content', () => {
    expect(toContent(toDraft(RESUME_CONTENT_FIXTURE))).toEqual(RESUME_CONTENT_FIXTURE);
  });

  it('gives every array element its own key', () => {
    const draft = toDraft(content);
    const keys = [...draft.person.contacts, ...draft.sections].map((item) => item.key);

    expect(new Set(keys).size).toBe(keys.length);
  });

  it('drops removed rows and blank strings, and nulls cleared optional fields and location links', () => {
    const draft = toDraft(content);
    const [section] = draft.sections;
    if (section?.value.type !== 'languages') {
      throw new Error('expected the languages section');
    }
    const [english] = section.value.items;
    const items = insertItem(removeItem(section.value.items, english?.key ?? ''), '  ');

    const result = toContent({
      ...draft,
      person: { ...draft.person, headline: ' ' },
      sections: [{ ...section, value: { ...section.value, items } }],
    });

    expect(result.person.headline).toBeNull();
    expect(result.person.contacts[0]?.href).toBeNull();
    expect(result.sections).toEqual([{ type: 'languages', title: 'Languages', items: ['German'] }]);
  });

  it('nulls a blank project stack and keeps a filled one', () => {
    const project = {
      fromDate: 'May 2020',
      toDate: null,
      role: 'Engineer',
      domain: null,
      achievements: [],
    };
    const projects = [
      { ...project, stack: '   ' },
      { ...project, stack: 'Java, Spring' },
    ];
    const withStack: ResumeContent = {
      ...content,
      sections: [
        {
          type: 'experience',
          title: 'Experience',
          items: [{ name: 'Acme', fromDate: 'May 2020', toDate: null, projects }],
        },
      ],
    };

    expect(toContent(toDraft(withStack)).sections).toMatchObject([
      { items: [{ projects: [{ stack: null }, { stack: 'Java, Spring' }] }] },
    ]);
  });

  it('keeps an untouched blank end date, which null would print as "Present"', () => {
    const blankEnd: ResumeContent = {
      ...content,
      sections: [
        {
          type: 'experience',
          title: 'Experience',
          items: [{ name: 'Acme', fromDate: 'May 2020', toDate: '', projects: [] }],
        },
      ],
    };

    expect(toContent(toDraft(blankEnd)).sections).toEqual(blankEnd.sections);
  });
});
