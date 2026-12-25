export interface DraftItem<T> {
  readonly key: string;
  readonly value: T;
  readonly removed: boolean;
}

export type DraftList<T> = readonly DraftItem<T>[];

let lastKey = 0;

export function newItem<T>(value: T): DraftItem<T> {
  lastKey += 1;
  return { key: String(lastKey), value, removed: false };
}

export function insertItem<T>(list: DraftList<T>, value: T, index = list.length): DraftList<T> {
  return list.toSpliced(index, 0, newItem(value));
}

export function replaceItemValue<T>(list: DraftList<T>, key: string, value: T): DraftList<T> {
  return list.map((item) => (item.key === key ? { ...item, value } : item));
}

export function removeItem<T>(list: DraftList<T>, key: string): DraftList<T> {
  return list.map((item) => (item.key === key ? { ...item, removed: true } : item));
}

export function restoreItem<T>(list: DraftList<T>, key: string): DraftList<T> {
  return list.map((item) => (item.key === key ? { ...item, removed: false } : item));
}

export function moveItem<T>(list: DraftList<T>, key: string, step: -1 | 1): DraftList<T> {
  const from = list.findIndex((item) => item.key === key);
  let to = from + step;
  while (list[to]?.removed) {
    to += step;
  }
  const moved = list[from];
  const neighbour = list[to];
  if (!moved || !neighbour) {
    return list;
  }
  return list.with(from, neighbour).with(to, moved);
}

export function itemRows<T>(list: DraftList<T>) {
  const kept = list.filter((item) => !item.removed);
  return list.map((item) => {
    const index = kept.indexOf(item);
    return { item, number: index + 1, first: index === 0, last: index === kept.length - 1 };
  });
}
