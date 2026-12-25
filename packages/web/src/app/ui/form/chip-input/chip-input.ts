import { ChangeDetectionStrategy, Component, input, model, output } from '@angular/core';
import { Button } from '../../button/button';

let nextId = 0;

@Component({
  selector: 'mr-chip-input',
  imports: [Button],
  templateUrl: './chip-input.html',
  styleUrl: './chip-input.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ChipInput {
  protected readonly errorId = `chip-error-${nextId++}`;

  readonly value = model.required<string>();
  readonly label = input.required<string>();
  readonly removeLabel = input.required<string>();
  readonly error = input<string | null>(null);
  readonly removed = output<void>();
}
