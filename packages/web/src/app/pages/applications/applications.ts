import { ChangeDetectionStrategy, Component, computed, inject, signal, viewChild } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import { ApplicationApi } from '../../api/application-api';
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
  private readonly api = inject(ApplicationApi);

  protected readonly applications = computed(() =>
    this.api.applications.hasValue() ? this.api.applications.value() : [],
  );
  protected readonly loadState = computed<'loading' | 'failed' | 'ready'>(() => {
    if (this.api.applications.error() !== undefined) {
      return 'failed';
    }
    return this.api.applications.hasValue() ? 'ready' : 'loading';
  });

  protected readonly query = signal('');
  protected readonly statusFilter = signal<StatusFilter>('all');

  private readonly matching = computed(() => {
    const query = this.query().trim().toLowerCase();
    return this.applications().filter((application) =>
      `${application.company ?? ''} ${application.position ?? ''}`.toLowerCase().includes(query),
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
