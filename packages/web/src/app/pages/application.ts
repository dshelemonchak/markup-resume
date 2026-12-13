export const APPLICATION_STATUSES = [
  'saved',
  'applied',
  'interview',
  'offer',
  'rejected',
  'noReply',
] as const;

export type ApplicationStatus = (typeof APPLICATION_STATUSES)[number];

/** A vacancy the user applied to, or saved to apply to. */
export interface Application {
  readonly id: string;
  readonly company: string;
  readonly position: string;
  readonly vacancyUrl: string;
  readonly status: ApplicationStatus;
  /** The CV revision sent, as `slug@number`; null while nothing is sent. */
  readonly sentRevision: string | null;
  readonly hasLetter: boolean;
  readonly updatedAt: string;
}
