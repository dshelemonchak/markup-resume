import type { ResumeProblemDto } from '../../api/resume-api';
import type { Contact } from '../resume-content/resume-content';
import { type ResumeDraft, sentItems } from '../resume-draft/resume-draft-content';
import type { DraftItem } from '../../ui/form/draft-list';

export interface FieldProblem {
  readonly id: string;
  readonly key: string;
  readonly field: string;
  readonly section: string;
  readonly trail: readonly string[];
  readonly label: string;
  readonly code: string;
  readonly sent: string;
}

export interface ResolvedProblems {
  readonly fields: readonly FieldProblem[];
  readonly message: string | null;
}

const LABELS: Readonly<Record<string, string>> = {
  title: 'title',
  template: 'template',
  'person.name': 'name',
  'person.headline': 'headline',
  'person.contacts.label': 'contactLabel',
  'person.contacts.kind': 'contactKind',
  'person.contacts.href': 'contactLink',
  sections: 'section',
  'sections.title': 'sectionTitle',
  'sections.paragraphs': 'paragraph',
  'sections.items': 'language',
  'sections.items.heading': 'groupHeading',
  'sections.items.skills': 'skill',
  'sections.items.name': 'employerName',
  'sections.items.fromDate': 'fromDate',
  'sections.items.toDate': 'toDate',
  'sections.items.degrees.degreeName': 'degreeName',
  'sections.items.degrees.fromDate': 'fromDate',
  'sections.items.degrees.toDate': 'toDate',
  'sections.items.projects.role': 'role',
  'sections.items.projects.domain': 'domain',
  'sections.items.projects.fromDate': 'fromDate',
  'sections.items.projects.toDate': 'toDate',
  'sections.items.projects.achievements': 'achievement',
  'sections.items.projects.stack': 'stack',
};

const NAME_LABELS: Readonly<Record<string, string>> = { education: 'schoolName', projects: 'projectName' };

export function resolveProblems(draft: ResumeDraft, problems: readonly ResumeProblemDto[]): ResolvedProblems {
  const fields = new Map<string, FieldProblem>();
  let message: string | null = null;
  for (const problem of problems) {
    const resolved = resolveProblem(draft, problem);
    if (resolved) {
      fields.set(resolved.id, resolved);
    } else {
      message ??= problem.message;
    }
  }
  return { fields: [...fields.values()], message };
}

export function openProblems(draft: ResumeDraft, fields: readonly FieldProblem[]): readonly FieldProblem[] {
  const values = itemValues(draft, new Map([['', draft]]));
  return fields.filter(
    (problem) =>
      values.has(problem.key) &&
      valueAsSent(values.get(problem.key), problem.field, problem.code) === problem.sent,
  );
}

function resolveProblem(draft: ResumeDraft, problem: ResumeProblemDto): FieldProblem | null {
  let node: unknown = draft;
  let tail: string[] = [];
  const names: string[] = [];
  const items: DraftItem<unknown>[] = [];
  for (const [, name, index] of (problem.path ?? '').matchAll(/([^.[\]]+)|\[(\d+)\]/g)) {
    if (name !== undefined) {
      node = (node as Record<string, unknown> | undefined)?.[name];
      names.push(name);
      tail.push(name);
    } else {
      const item = Array.isArray(node) ? sentItems(node as DraftItem<unknown>[])[Number(index)] : undefined;
      if (!item) {
        return null;
      }
      items.push(item);
      node = item.value;
      tail = [];
    }
  }
  const shape = names.join('.');
  let label = LABELS[shape];
  if (!label) {
    return null;
  }
  const type = shape.startsWith('sections')
    ? (items[0]?.value as { type: string } | undefined)?.type
    : undefined;
  if (shape === 'sections.items.name') {
    label = NAME_LABELS[type!] ?? label;
  }
  const field = tail.join('.');
  if (type === 'projects' && /projects\.(from|to)Date$/.test(shape)) {
    items.pop();
  }
  const keys = items.map((item) => item.key);
  const section = type ? keys[0]! : shape.startsWith('person') ? 'person' : 'cv';
  const key = keys.at(-1) ?? '';
  return {
    id: field ? `${key}/${field}` : key,
    key,
    field,
    section,
    trail: type ? keys : [section, ...keys],
    label,
    code: problem.code,
    sent: valueAsSent(items.at(-1)?.value ?? draft, field, problem.code),
  };
}

function valueAsSent(item: unknown, field: string, code: string): string {
  const value = field
    .split('.')
    .filter(Boolean)
    .reduce((node, name) => (node as Record<string, unknown>)[name], item);
  const text = (value as string | null | undefined) ?? '';
  return code === 'link-not-allowed' ? `${(item as Contact).kind} ${text}` : text;
}

function itemValues(node: unknown, values: Map<string, unknown>): Map<string, unknown> {
  if (Array.isArray(node)) {
    for (const item of node as DraftItem<unknown>[]) {
      if (!item.removed) {
        values.set(item.key, item.value);
        itemValues(item.value, values);
      }
    }
  } else if (typeof node === 'object' && node !== null) {
    Object.values(node).forEach((value) => itemValues(value, values));
  }
  return values;
}
