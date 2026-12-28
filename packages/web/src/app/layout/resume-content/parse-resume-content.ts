import type { ResumeContent } from './resume-content';

export type JsonProblem =
  | { readonly kind: 'syntax'; readonly message: string }
  | { readonly kind: 'shape'; readonly path: string; readonly expected: string };

type Shape =
  | 'string'
  | 'string or null'
  | { readonly arrayOf: Shape }
  | { readonly oneOf: readonly string[] }
  | { readonly fields: Fields }
  | { readonly tag: string; readonly variants: Readonly<Record<string, Fields>> };

type Fields = Readonly<Record<string, Shape>>;

const STRINGS: Shape = { arrayOf: 'string' };

const PROJECT: Fields = {
  fromDate: 'string',
  toDate: 'string or null',
  role: 'string',
  domain: 'string or null',
  achievements: STRINGS,
  stack: 'string or null',
};

const EMPLOYERS: Shape = {
  arrayOf: {
    fields: {
      name: 'string',
      fromDate: 'string',
      toDate: 'string or null',
      projects: { arrayOf: { fields: PROJECT } },
    },
  },
};

const DEGREE: Fields = { fromDate: 'string', toDate: 'string or null', degreeName: 'string' };

const SECTION: Shape = {
  tag: 'type',
  variants: {
    summary: { title: 'string', paragraphs: STRINGS },
    skills: { title: 'string', items: { arrayOf: { fields: { heading: 'string', skills: STRINGS } } } },
    education: {
      title: 'string',
      items: { arrayOf: { fields: { name: 'string', degrees: { arrayOf: { fields: DEGREE } } } } },
    },
    experience: { title: 'string', items: EMPLOYERS },
    projects: { title: 'string', items: EMPLOYERS },
    languages: { title: 'string', items: STRINGS },
  },
};

const CONTACT: Fields = {
  kind: { oneOf: ['EMAIL', 'PHONE', 'LINKEDIN', 'GITHUB', 'TELEGRAM', 'WEBSITE', 'LOCATION'] },
  label: 'string',
  href: 'string or null',
};

const RESUME: Shape = {
  fields: {
    title: 'string',
    template: 'string',
    person: {
      fields: { name: 'string', headline: 'string or null', contacts: { arrayOf: { fields: CONTACT } } },
    },
    sections: { arrayOf: SECTION },
  },
};

class ShapeMismatch extends Error {
  constructor(
    readonly path: string,
    readonly expected: string,
  ) {
    super();
  }
}

export function parseResumeContent(text: string): { content: ResumeContent } | { problem: JsonProblem } {
  let value: unknown;
  try {
    value = JSON.parse(text);
  } catch (error) {
    return { problem: { kind: 'syntax', message: (error as SyntaxError).message } };
  }
  try {
    return { content: checkShape(value, RESUME, '') as ResumeContent };
  } catch (error) {
    if (error instanceof ShapeMismatch) {
      return { problem: { kind: 'shape', path: error.path, expected: error.expected } };
    }
    throw error;
  }
}

function checkShape(value: unknown, shape: Shape, path: string): unknown {
  if (shape === 'string or null' && (value === undefined || value === null)) {
    return null;
  }
  if (typeof shape === 'string') {
    if (typeof value !== 'string') {
      throw new ShapeMismatch(path, shape);
    }
    return value;
  }
  if ('arrayOf' in shape) {
    if (!Array.isArray(value)) {
      throw new ShapeMismatch(path, 'array');
    }
    return value.map((element: unknown, index) => checkShape(element, shape.arrayOf, `${path}[${index}]`));
  }
  if ('oneOf' in shape) {
    if (typeof value !== 'string' || !shape.oneOf.includes(value)) {
      throw new ShapeMismatch(path, shape.oneOf.join(', '));
    }
    return value;
  }
  if (typeof value !== 'object' || value === null || Array.isArray(value)) {
    throw new ShapeMismatch(path, 'object');
  }
  const object = value as Record<string, unknown>;
  if ('fields' in shape) {
    return checkFields(object, shape.fields, path);
  }
  const names = Object.keys(shape.variants);
  const name = checkShape(object[shape.tag], { oneOf: names }, fieldPath(path, shape.tag)) as string;
  return checkFields(object, shape.variants[name]!, path);
}

function checkFields(object: Record<string, unknown>, fields: Fields, path: string): unknown {
  const checked = Object.entries(fields).map(([field, shape]) => [
    field,
    checkShape(object[field], shape, fieldPath(path, field)),
  ]);
  return { ...object, ...Object.fromEntries(checked) };
}

function fieldPath(path: string, field: string): string {
  return path ? `${path}.${field}` : field;
}
