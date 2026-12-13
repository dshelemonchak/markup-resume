/** The two states of the sheet on a phone: a bar at the bottom, or the card over almost the whole screen. */
export type SheetPosition = 'collapsed' | 'expanded';

/** Shorter moves are a tap, not a swipe. */
export const SWIPE_MIN_PX = 40;

/**
 * Where a vertical swipe on the sheet's grabber leaves it: up expands it, down collapses it to the bar, and down
 * on the bar closes it (null).
 */
export function positionAfterSwipe(position: SheetPosition, distanceY: number): SheetPosition | null {
  if (distanceY <= -SWIPE_MIN_PX) {
    return 'expanded';
  }
  if (distanceY >= SWIPE_MIN_PX) {
    return position === 'expanded' ? 'collapsed' : null;
  }
  return position;
}
