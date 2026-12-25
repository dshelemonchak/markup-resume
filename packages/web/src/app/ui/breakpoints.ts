import { DestroyRef, type WritableSignal, inject, signal } from '@angular/core';

// Bootstrap's grid breakpoints as media queries, for code; the styles use the mixins of styles/_breakpoints.scss.

/** A phone: below md (768 px), as media-breakpoint-down(md). */
export const PHONE = '(max-width: 767.98px)';

/** A wide screen: from xl (1200 px), as media-breakpoint-up(xl). */
export const WIDE_SCREEN = '(min-width: 1200px)';

export function injectMediaQuery(query: string): WritableSignal<boolean> {
  const list = window.matchMedia?.(query);
  const matches = signal(list?.matches ?? false);
  const update = (event: MediaQueryListEvent) => matches.set(event.matches);
  list?.addEventListener?.('change', update);
  inject(DestroyRef).onDestroy(() => list?.removeEventListener?.('change', update));
  return matches;
}
