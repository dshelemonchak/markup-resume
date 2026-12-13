import { ChangeDetectionStrategy, Component, input, model } from '@angular/core';

let nextId = 0;

/** A search box with a label for screen readers; the label is also the placeholder unless one is given. */
@Component({
  selector: 'mr-search-field',
  templateUrl: './search-field.html',
  styleUrl: './search-field.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SearchField {
  readonly label = input.required<string>();
  readonly placeholder = input<string | null>(null);
  readonly value = model('');

  protected readonly id = `search-field-${nextId++}`;
}
