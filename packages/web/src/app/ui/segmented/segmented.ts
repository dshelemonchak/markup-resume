import { ChangeDetectionStrategy, Component, input } from '@angular/core';

/**
 * A sunken track that holds `<mr-button variant="segment">` side by side, named as a group for screen readers:
 * the Visual / ATS switch and the zoom (DESIGN.md: both bars speak the same language). A segment that is on is
 * raised on the track.
 */
@Component({
  selector: 'mr-segmented',
  templateUrl: './segmented.html',
  styleUrl: './segmented.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Segmented {
  readonly label = input.required<string>();
}
