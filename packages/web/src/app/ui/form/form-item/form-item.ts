import { NgTemplateOutlet } from '@angular/common';
import { ChangeDetectionStrategy, Component, input, model, output } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import { Button } from '../../button/button';
import { DummyMark } from '../../dummy-mark/dummy-mark';
import { ItemActions } from '../item-actions/item-actions';
import { TextField } from '../text-field/text-field';

@Component({
  selector: 'mr-form-item',
  imports: [Button, DummyMark, ItemActions, NgTemplateOutlet, TextField, TranslocoPipe],
  templateUrl: './form-item.html',
  styleUrl: './form-item.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class FormItem {
  readonly title = model.required<string>();
  readonly titleLabel = input.required<string>();
  readonly titleBelow = input(false);
  readonly placeholder = input('');
  readonly titleError = input<string | null>(null);
  readonly name = input.required<string>();
  readonly first = input(false);
  readonly last = input(false);
  readonly collapsible = input(false);
  readonly open = input(true);
  readonly summary = input('');
  readonly toggled = output<void>();
  readonly moved = output<-1 | 1>();
  readonly removed = output<void>();
}
