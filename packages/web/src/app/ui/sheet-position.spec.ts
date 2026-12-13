import { positionAfterSwipe } from './sheet-position';

describe('positionAfterSwipe', () => {
  it('expands the sheet on a swipe up', () => {
    expect(positionAfterSwipe('collapsed', -40)).toBe('expanded');
    expect(positionAfterSwipe('expanded', -200)).toBe('expanded');
  });

  it('collapses it to the bar on a swipe down, and closes the bar on another', () => {
    expect(positionAfterSwipe('expanded', 40)).toBe('collapsed');
    expect(positionAfterSwipe('collapsed', 120)).toBeNull();
  });

  it('leaves it where it is after a short move', () => {
    expect(positionAfterSwipe('collapsed', -39)).toBe('collapsed');
    expect(positionAfterSwipe('expanded', 39)).toBe('expanded');
  });
});
