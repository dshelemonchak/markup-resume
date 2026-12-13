import { ChangeDetectionStrategy, Component, computed, signal, viewChild } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import { WIDE_SCREEN } from '../../ui/breakpoints';
import { Button } from '../../ui/button/button';
import { DummyMark } from '../../ui/dummy-mark/dummy-mark';
import { FilterChips } from '../../ui/filter-chips/filter-chips';
import { GlassPanel } from '../../ui/glass-panel/glass-panel';
import { SearchField } from '../../ui/search-field/search-field';
import { Sheet } from '../../ui/sheet/sheet';
import { APPLICATION_STATUSES, type Application, type ApplicationStatus } from '../application';
import { ApplicationCard } from '../application-card/application-card';
import { ApplicationDetails } from '../application-details/application-details';
import { ApplicationsTable } from '../applications-table/applications-table';

/** t(applications.status.all) */

type StatusFilter = ApplicationStatus | 'all';

// shortcut: placeholder data until the applications API exists; replace with a request then.
const APPLICATIONS: readonly Application[] = [
  {
    id: 'a',
    company: 'Company A',
    position: 'Senior Angular Developer',
    vacancyUrl: 'https://example.com/jobs/senior-angular',
    status: 'interview',
    sentRevision: 'angular-senior@7',
    hasLetter: true,
    updatedAt: '2026-11-09',
  },
  {
    id: 'b',
    company: 'Company B',
    position: 'Fullstack Engineer (Node, Angular)',
    vacancyUrl: 'https://example.com/jobs/fullstack',
    status: 'applied',
    sentRevision: 'fullstack@3',
    hasLetter: true,
    updatedAt: '2026-11-08',
  },
  {
    id: 'c',
    company: 'Company C',
    position: 'Frontend Lead',
    vacancyUrl: 'https://example.com/jobs/frontend-lead',
    status: 'saved',
    sentRevision: null,
    hasLetter: false,
    updatedAt: '2026-11-08',
  },
  {
    id: 'd',
    company: 'Company D',
    position: 'Node.js Backend Developer',
    vacancyUrl: 'https://example.com/jobs/node-backend',
    status: 'noReply',
    sentRevision: 'node-backend@2',
    hasLetter: true,
    updatedAt: '2026-11-03',
  },
  {
    id: 'e',
    company: 'Company E',
    position: 'Angular Developer',
    vacancyUrl: 'https://example.com/jobs/angular',
    status: 'rejected',
    sentRevision: 'angular-senior@5',
    hasLetter: false,
    updatedAt: '2026-10-30',
  },
  {
    id: 'f',
    company: 'Company F',
    position: 'Senior Frontend Engineer',
    vacancyUrl: 'https://example.com/jobs/senior-frontend',
    status: 'offer',
    sentRevision: 'angular-senior@6',
    hasLetter: true,
    updatedAt: '2026-10-24',
  },
  {
    id: 'g',
    company: 'Company G',
    position: 'TypeScript Developer',
    vacancyUrl: 'https://example.com/jobs/typescript',
    status: 'applied',
    sentRevision: 'fullstack@2',
    hasLetter: true,
    updatedAt: '2026-10-22',
  },
];

/**
 * The applications tracker: every vacancy applied to, its status and the CV revision sent.
 * A table on a tablet and wider, cards on a phone; search and the status filter narrow the list.
 * The picked application's details sit beside the list on a wide screen; narrower, they open in a sheet.
 */
@Component({
  selector: 'mr-applications',
  imports: [
    ApplicationCard,
    ApplicationDetails,
    ApplicationsTable,
    Button,
    DummyMark,
    FilterChips,
    GlassPanel,
    SearchField,
    Sheet,
    TranslocoPipe,
  ],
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
    (['all', ...APPLICATION_STATUSES] as const).map((key) => ({
      key,
      count: this.matching().filter((application) => key === 'all' || application.status === key).length,
    })),
  );

  protected readonly visible = computed(() => {
    const filter = this.statusFilter();
    return this.matching().filter((application) => filter === 'all' || application.status === filter);
  });

  private readonly picked = signal<Application | null>(null);
  /** The application shown in the details: the one picked, else the first in the list. */
  protected readonly selected = computed(() => this.picked() ?? this.visible()[0] ?? null);
  protected readonly sheetOpen = signal(false);

  private readonly sheet = viewChild.required(Sheet);

  protected openDetails(application: Application): void {
    this.picked.set(application);
    // shortcut: the layout is chosen when the details open; a sheet left open while the window widens stays.
    if (!window.matchMedia(WIDE_SCREEN).matches) {
      this.sheetOpen.set(true);
      this.sheet().open();
    }
  }

  protected closeDetails(): void {
    this.sheet().close();
  }
}
