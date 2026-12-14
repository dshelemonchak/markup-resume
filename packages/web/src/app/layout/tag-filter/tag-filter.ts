import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import { Button } from '../../ui/button/button';
import { FilterChips } from '../../ui/filter-chips/filter-chips';
import type { ResumeTag } from '../resume-list-item';
import { TagDot } from '../tag-dot/tag-dot';

/** Filter chips of the CV list: "All" and one chip per tag in use; one is chosen at a time. */
@Component({
  selector: 'mr-tag-filter',
  imports: [Button, FilterChips, TagDot, TranslocoPipe],
  templateUrl: './tag-filter.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class TagFilter {
  /** The tags to offer, in the order to show them. */
  readonly tags = input.required<readonly ResumeTag[]>();
  /** The chosen tag; null is "All". */
  readonly selected = input<ResumeTag | null>(null);
  readonly selectTag = output<ResumeTag | null>();
}
