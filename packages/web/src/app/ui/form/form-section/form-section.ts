import { ChangeDetectionStrategy, Component, input, model, signal } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import { Button } from '../../button/button';
import { TextField } from '../text-field/text-field';

let nextId = 0;

@Component({
  selector: 'mr-form-section',
  imports: [Button, TextField, TranslocoPipe],
  templateUrl: './form-section.html',
  styleUrl: './form-section.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class FormSection {
  readonly title = model.required<string>();
  readonly titleLabel = input('');
  readonly summary = input('');
  readonly titleError = input<string | null>(null);
  readonly error = input<string | null>(null);
  readonly errorSummary = input<string | null>(null);

  protected readonly open = signal(false);
  protected readonly bodyId = `form-section-${nextId++}`;
}
