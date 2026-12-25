import { toResumeListItem } from './to-resume-list-item';

describe('toResumeListItem', () => {
  it.each([false, true])('maps a server summary with pinned=%s to a sidebar item', (pinned) => {
    const item = toResumeListItem(
      {
        slug: 'sample',
        title: 'Sample CV',
        revision: 1,
        updatedAt: '2026-10-27T19:56:58.595Z',
        pinned,
        tags: ['angular', 'java'],
      },
      'en-GB',
    );
    expect(item).toEqual(
      expect.objectContaining({
        slug: 'sample',
        title: 'Sample CV',
        status: 'not-exported',
        pinned,
        tags: ['angular', 'java'],
      }),
    );
    expect(item.subtitle.startsWith('sample · 27 Oct')).toBe(true);
  });
});
