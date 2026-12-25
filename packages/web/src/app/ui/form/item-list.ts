import { ElementRef, Injector, type WritableSignal, afterNextRender, computed, inject } from '@angular/core';
import {
  type DraftList,
  insertItem,
  itemRows,
  moveItem,
  removeItem,
  replaceItemValue,
  restoreItem,
} from './draft-list';

export function injectItemList<T>(list: WritableSignal<DraftList<T>>) {
  const injector = inject(Injector);
  const element = inject<ElementRef<HTMLElement>>(ElementRef);

  const focus = (key: string, selector: string) =>
    afterNextRender(
      () => element.nativeElement.querySelector<HTMLElement>(`[data-key="${key}"] ${selector}`)?.focus(),
      { injector },
    );

  return {
    rows: computed(() => itemRows(list())),
    focus,
    add(value: T, selector = 'input'): void {
      const added = insertItem(list(), value);
      list.set(added);
      focus(added.at(-1)!.key, selector);
    },
    change(key: string, change: Partial<T>): void {
      const item = list().find((candidate) => candidate.key === key)!;
      list.set(replaceItemValue(list(), key, { ...item.value, ...change }));
    },
    remove(key: string): void {
      list.set(removeItem(list(), key));
      focus(key, 'button');
    },
    restore(key: string, selector = 'input'): void {
      list.set(restoreItem(list(), key));
      focus(key, selector);
    },
    move(key: string, step: -1 | 1): void {
      list.set(moveItem(list(), key, step));
      focus(key, '.more');
    },
  };
}
