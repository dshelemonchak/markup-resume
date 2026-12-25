import { toShownDate, toStoredDate } from './resume-date';

describe('resume dates', () => {
  it('shows an exact English month and year as MM.YYYY', () => {
    expect(toShownDate('January 2019')).toBe('01.2019');
    expect(toShownDate('December 2024')).toBe('12.2024');
  });

  it('shows anything else as stored', () => {
    for (const stored of ['', '2019', 'march 2019', 'Mar 2019', 'March  2019', 'March 19', 'Spring 2019']) {
      expect(toShownDate(stored)).toBe(stored);
    }
    expect(toShownDate('March 2019 ')).toBe('March 2019 ');
  });

  it('stores a valid MM.YYYY as English month and year', () => {
    expect(toStoredDate('01.2019')).toBe('January 2019');
    expect(toStoredDate('12.2024')).toBe('December 2024');
  });

  it('stores anything else as typed', () => {
    for (const typed of ['', '3.2019', '00.2019', '13.2019', '03.201', '03.20190', '03/2019', ' 03.2019']) {
      expect(toStoredDate(typed)).toBe(typed);
    }
  });
});
