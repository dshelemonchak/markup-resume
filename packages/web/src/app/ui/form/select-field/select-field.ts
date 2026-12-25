import { ChangeDetectionStrategy, Component, input, model } from '@angular/core';

export interface SelectOption {
  readonly value: string;
  readonly label: string;
}

let nextId = 0;

@Component({
  selector: 'mr-select-field',
  templateUrl: './select-field.html',
  styleUrl: './select-field.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SelectField {
  readonly label = input.required<string>();
  readonly options = input.required<readonly SelectOption[]>();
  readonly value = model('');
  readonly error = input<string | null>(null);

  protected readonly id = `select-field-${nextId++}`;
}
