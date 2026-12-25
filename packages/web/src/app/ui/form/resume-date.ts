const MONTHS = [
  'January',
  'February',
  'March',
  'April',
  'May',
  'June',
  'July',
  'August',
  'September',
  'October',
  'November',
  'December',
];

export function toShownDate(stored: string): string {
  const match = /^([A-Z][a-z]+) (\d{4})$/.exec(stored);
  const month = match ? MONTHS.indexOf(match[1]!) + 1 : 0;
  return month ? `${String(month).padStart(2, '0')}.${match![2]}` : stored;
}

export function toStoredDate(typed: string): string {
  const match = /^(0[1-9]|1[0-2])\.(\d{4})$/.exec(typed);
  return match ? `${MONTHS[Number(match[1]) - 1]} ${match[2]}` : typed;
}

export function shownDateRange(from: string, to: string | null, present: string): string {
  return from || to ? `${toShownDate(from)} – ${to ? toShownDate(to) : present}` : '';
}
