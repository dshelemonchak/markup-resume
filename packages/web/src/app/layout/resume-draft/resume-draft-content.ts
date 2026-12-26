import type { ResumeContent } from '../resume-content/resume-content';
import { type DraftItem, newItem } from '../../ui/form/draft-list';

export type Drafted<T> = T extends readonly (infer E)[]
  ? readonly DraftItem<Drafted<E>>[]
  : T extends object
    ? { readonly [K in keyof T]: Drafted<T[K]> }
    : T;

export type ResumeDraft = Drafted<ResumeContent>;

const OPTIONAL_FIELDS: ReadonlySet<string> = new Set(['headline', 'href', 'domain', 'stack']);

export function toDraft(content: ResumeContent): ResumeDraft {
  return draftNode(content) as ResumeDraft;
}

export function toContent(draft: ResumeDraft): ResumeContent {
  return contentNode(draft) as ResumeContent;
}

export function sentItems(items: readonly DraftItem<unknown>[]): readonly DraftItem<unknown>[] {
  return items.filter((item) => !item.removed && !isBlank(item.value));
}

function draftNode(node: unknown): unknown {
  if (Array.isArray(node)) {
    return node.map((element: unknown) => newItem(draftNode(element)));
  }
  if (typeof node === 'object' && node !== null) {
    return Object.fromEntries(Object.entries(node).map(([field, value]) => [field, draftNode(value)]));
  }
  return node;
}

function contentNode(node: unknown): unknown {
  if (Array.isArray(node)) {
    return sentItems(node as DraftItem<unknown>[]).map((item) => contentNode(item.value));
  }
  if (typeof node === 'object' && node !== null) {
    const object: Record<string, unknown> = Object.fromEntries(
      Object.entries(node).map(([field, value]) => [
        field,
        OPTIONAL_FIELDS.has(field) && isBlank(value) ? null : contentNode(value),
      ]),
    );
    return object['kind'] === 'LOCATION' ? { ...object, href: null } : object;
  }
  return node;
}

function isBlank(value: unknown): boolean {
  return typeof value === 'string' && value.trim() === '';
}
