import {
  type DraftList,
  insertItem,
  moveItem,
  newItem,
  removeItem,
  replaceItemValue,
  restoreItem,
} from './resume-draft-list';

const a = newItem('a');
const b = newItem('b');
const c = newItem('c');
const list = [a, b, c];
const values = (items: DraftList<string>) => items.map((item) => item.value);

describe('resume draft list', () => {
  it('inserts at the end or at an index', () => {
    expect(values(insertItem(list, 'd'))).toEqual(['a', 'b', 'c', 'd']);
    expect(values(insertItem(list, 'd', 1))).toEqual(['a', 'd', 'b', 'c']);
  });

  it('replaces a value under the same key', () => {
    expect(replaceItemValue(list, b.key, 'x')[1]).toEqual({ ...b, value: 'x' });
  });

  it('flags a removed item and restores it', () => {
    const removed = removeItem(list, b.key);

    expect(removed[1]?.removed).toBe(true);
    expect(restoreItem(removed, b.key)).toEqual(list);
  });

  it('swaps with the nearest neighbour that is not removed', () => {
    const removed = removeItem(list, b.key);

    expect(values(moveItem(removed, c.key, -1))).toEqual(['c', 'b', 'a']);
    expect(values(moveItem(removed, a.key, 1))).toEqual(['c', 'b', 'a']);
  });

  it('leaves the list as it is at either end', () => {
    expect(moveItem(list, a.key, -1)).toBe(list);
    expect(moveItem(list, c.key, 1)).toBe(list);
  });
});
