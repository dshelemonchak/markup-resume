import { ChangeDetectionStrategy, Component, computed, input, model, signal } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import { toShownDate, toStoredDate } from '../resume-date';
import { TextField } from '../text-field/text-field';

@Component({
  selector: 'mr-date-range',
  imports: [TextField, TranslocoPipe],
  templateUrl: './date-range.html',
  styleUrl: './date-range.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DateRange {
  readonly from = model.required<string>();
  readonly to = model.required<string | null>();
  readonly itemName = input.required<string>();
  readonly fromError = input<string | null>(null);
  readonly toError = input<string | null>(null);

  protected readonly typedFrom = signal<string | null>(null);
  protected readonly typedTo = signal<string | null>(null);
  protected readonly shownFrom = computed(() => shown(this.typedFrom(), this.from()));
  protected readonly shownTo = computed(() => shown(this.typedTo(), this.to() ?? ''));

  protected typeFrom(typed: string): void {
    this.typedFrom.set(typed);
    this.from.set(toStoredDate(typed));
  }

  protected typeTo(typed: string): void {
    this.typedTo.set(typed);
    this.to.set(typed.trim() ? toStoredDate(typed) : null);
  }
}

function shown(typed: string | null, stored: string): string {
  return typed !== null && toStoredDate(typed) === stored ? typed : toShownDate(stored);
}
