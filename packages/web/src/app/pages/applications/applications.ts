import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, signal } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import { DummyMark } from '../../ui/dummy-mark/dummy-mark';

/**
 * t(applications.status.saved, applications.status.applied, applications.status.interview,
 * applications.status.offer, applications.status.rejected, applications.status.noReply, applications.status.all)
 */

const STATUSES = ['saved', 'applied', 'interview', 'offer', 'rejected', 'noReply'] as const;

type ApplicationStatus = (typeof STATUSES)[number];
type StatusFilter = ApplicationStatus | 'all';

interface Application {
  readonly id: string;
  readonly company: string;
  readonly position: string;
  readonly status: ApplicationStatus;
  /** The CV revision sent, as `slug@number`; null while nothing is sent. */
  readonly sentRevision: string | null;
  readonly hasLetter: boolean;
  readonly updatedAt: string;
}

// shortcut: placeholder data until the applications API exists; replace with a request then.
const APPLICATIONS: readonly Application[] = [
  {
    id: 'a',
    company: 'Company A',
    position: 'Senior Angular Developer',
    status: 'interview',
    sentRevision: 'angular-senior@7',
    hasLetter: true,
    updatedAt: '2026-11-09',
  },
  {
    id: 'b',
    company: 'Company B',
    position: 'Fullstack Engineer (Node, Angular)',
    status: 'applied',
    sentRevision: 'fullstack@3',
    hasLetter: true,
    updatedAt: '2026-11-08',
  },
  {
    id: 'c',
    company: 'Company C',
    position: 'Frontend Lead',
    status: 'saved',
    sentRevision: null,
    hasLetter: false,
    updatedAt: '2026-11-08',
  },
  {
    id: 'd',
    company: 'Company D',
    position: 'Node.js Backend Developer',
    status: 'noReply',
    sentRevision: 'node-backend@2',
    hasLetter: true,
    updatedAt: '2026-11-03',
  },
  {
    id: 'e',
    company: 'Company E',
    position: 'Angular Developer',
    status: 'rejected',
    sentRevision: 'angular-senior@5',
    hasLetter: false,
    updatedAt: '2026-10-30',
  },
  {
    id: 'f',
    company: 'Company F',
    position: 'Senior Frontend Engineer',
    status: 'offer',
    sentRevision: 'angular-senior@6',
    hasLetter: true,
    updatedAt: '2026-10-24',
  },
  {
    id: 'g',
    company: 'Company G',
    position: 'TypeScript Developer',
    status: 'applied',
    sentRevision: 'fullstack@2',
    hasLetter: true,
    updatedAt: '2026-10-22',
  },
];

/**
 * The applications tracker: every vacancy applied to, its status and the CV revision sent.
 * A table on wide screens, cards on a phone; search and the status filter narrow the list.
 */
@Component({
  selector: 'mr-applications',
  imports: [DatePipe, DummyMark, TranslocoPipe],
  templateUrl: './applications.html',
  styleUrl: './applications.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Applications {
  protected readonly query = signal('');
  protected readonly statusFilter = signal<StatusFilter>('all');

  private readonly matching = computed(() => {
    const query = this.query().trim().toLowerCase();
    return APPLICATIONS.filter((application) =>
      `${application.company} ${application.position}`.toLowerCase().includes(query),
    );
  });

  protected readonly filters = computed(() =>
    (['all', ...STATUSES] as const).map((key) => ({
      key,
      count: this.matching().filter((application) => key === 'all' || application.status === key).length,
    })),
  );

  protected readonly visible = computed(() => {
    const filter = this.statusFilter();
    return this.matching().filter((application) => filter === 'all' || application.status === filter);
  });
}
