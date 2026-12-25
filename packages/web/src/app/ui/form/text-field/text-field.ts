import { ChangeDetectionStrategy, Component, input, model } from '@angular/core';

let nextId = 0;

@Component({
  selector: 'mr-text-field',
  templateUrl: './text-field.html',
  styleUrl: './text-field.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class TextField {
  readonly label = input.required<string>();
  readonly placeholder = input('');
  readonly error = input<string | null>(null);
  readonly multiline = input(false);
  readonly value = model('');

  protected readonly id = `text-field-${nextId++}`;
}
