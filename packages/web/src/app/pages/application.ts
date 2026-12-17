export const APPLICATION_STATUSES = [
  'saved',
  'applied',
  'interview',
  'offer',
  'rejected',
  'noReply',
] as const;

export type ApplicationStatus = (typeof APPLICATION_STATUSES)[number];

/** A vacancy the user applied to, or saved to apply to. Mirrors ApplicationView in server/.../application/. */
export interface Application {
  readonly id: string;
  readonly company: string | null;
  readonly position: string | null;
  readonly vacancyUrl: string | null;
  readonly status: ApplicationStatus;
  /** The CV revision sent, as `slug@number`; null while nothing is sent. */
  readonly sentRevision: string | null;
  /** The CV the revision belongs to no longer exists. */
  readonly resumeDeleted: boolean;
  readonly hasLetter: boolean;
  readonly appliedAt: string | null;
  readonly updatedAt: string;
  readonly stack: string | null;
  readonly salaryText: string | null;
  readonly employmentNote: string | null;
  readonly nextStep: string | null;
  readonly comment: string | null;
}
