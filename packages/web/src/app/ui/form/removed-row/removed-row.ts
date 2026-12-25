import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import { Button } from '../../button/button';

@Component({
  selector: 'mr-removed-row',
  imports: [Button, TranslocoPipe],
  templateUrl: './removed-row.html',
  styleUrl: './removed-row.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class RemovedRow {
  readonly message = input.required<string>();
  readonly undo = output<void>();
}
