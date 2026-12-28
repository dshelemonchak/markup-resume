import { parseResumeContent } from './parse-resume-content';
import { RESUME_CONTENT_FIXTURE } from './resume-content.fixture';

const PERSON = { name: 'Alex', headline: null, contacts: [] };
const CONTENT = { title: 'CV', template: 'classic', person: PERSON, sections: [] };

function parse(value: unknown) {
  return parseResumeContent(JSON.stringify(value));
}

function shape(path: string, expected: string) {
  return { problem: { kind: 'shape', path, expected } };
}

describe('parseResumeContent', () => {
  it('returns valid content as typed', () => {
    expect(parse(RESUME_CONTENT_FIXTURE)).toEqual({ content: RESUME_CONTENT_FIXTURE });
  });

  it('reports text that is not JSON with the parser message', () => {
    expect(parseResumeContent('{')).toEqual({
      problem: { kind: 'syntax', message: expect.stringContaining('JSON') as string },
    });
  });

  it.each(['null', '[]', '"x"'])('expects an object at the root instead of %s', (text) => {
    expect(parseResumeContent(text)).toEqual(shape('', 'object'));
  });

  it('names a missing object', () => {
    expect(parse({ ...CONTENT, person: undefined })).toEqual(shape('person', 'object'));
  });

  it('names a missing required string', () => {
    expect(parse({ ...CONTENT, title: undefined })).toEqual(shape('title', 'string'));
  });

  it('expects an array of sections', () => {
    expect(parse({ ...CONTENT, sections: {} })).toEqual(shape('sections', 'array'));
  });

  it.each(['hobbies', 'toString', undefined])('lists the section types for the type %s', (type) => {
    expect(parse({ ...CONTENT, sections: [{ type, title: 'T' }] })).toEqual(
      shape('sections[0].type', 'summary, skills, education, experience, projects, languages'),
    );
  });

  it('lists the contact kinds', () => {
    const person = { ...PERSON, contacts: [{ kind: 'FAX', label: 'x' }] };
    expect(parse({ ...CONTENT, person })).toEqual(
      shape('person.contacts[0].kind', 'EMAIL, PHONE, LINKEDIN, GITHUB, TELEGRAM, WEBSITE, LOCATION'),
    );
  });

  it('gives the path of a deep wrong value', () => {
    const sections = [{ type: 'summary', title: 'T', paragraphs: ['a', 2] }];
    expect(parse({ ...CONTENT, sections })).toEqual(shape('sections[0].paragraphs[1]', 'string'));
  });

  it('rejects a number where null is allowed', () => {
    expect(parse({ ...CONTENT, person: { ...PERSON, headline: 1 } })).toEqual(
      shape('person.headline', 'string or null'),
    );
  });

  it('turns every missing nullable field into null', () => {
    const project = { fromDate: 'May 2020', role: 'R', achievements: [] };
    const sections = [
      { type: 'experience', title: 'T', items: [{ name: 'N', fromDate: 'x', projects: [project] }] },
      {
        type: 'education',
        title: 'T',
        items: [{ name: 'N', degrees: [{ fromDate: 'x', degreeName: 'D' }] }],
      },
    ];
    const person = { name: 'Alex', contacts: [{ kind: 'PHONE', label: '1' }] };

    expect(parse({ ...CONTENT, person, sections })).toEqual({
      content: {
        ...CONTENT,
        person: { name: 'Alex', headline: null, contacts: [{ kind: 'PHONE', label: '1', href: null }] },
        sections: [
          {
            ...sections[0],
            items: [
              {
                name: 'N',
                fromDate: 'x',
                toDate: null,
                projects: [{ ...project, toDate: null, domain: null, stack: null }],
              },
            ],
          },
          {
            ...sections[1],
            items: [{ name: 'N', degrees: [{ fromDate: 'x', degreeName: 'D', toDate: null }] }],
          },
        ],
      },
    });
  });

  it('keeps unknown fields', () => {
    const content = { ...CONTENT, extra: 1, person: { ...PERSON, nickname: 'Al' } };
    expect(parse(content)).toEqual({ content });
  });
});
