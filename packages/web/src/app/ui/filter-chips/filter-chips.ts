import { ChangeDetectionStrategy, Component, input } from '@angular/core';

/**
 * A row of filter toggles (`<mr-button variant="chip" [pressed]>`), named as a group for screen readers.
 * It wraps on wide screens and scrolls sideways on a phone.
 */
@Component({
  selector: 'mr-filter-chips',
  templateUrl: './filter-chips.html',
  styleUrl: './filter-chips.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class FilterChips {
  readonly label = input.required<string>();
}
