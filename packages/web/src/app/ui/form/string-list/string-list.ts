import { ChangeDetectionStrategy, Component, input, model } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import { type DraftList, replaceItemValue } from '../draft-list';
import { Button } from '../../button/button';
import { ItemActions } from '../item-actions/item-actions';
import { injectItemList } from '../item-list';
import { RemovedRow } from '../removed-row/removed-row';
import { TextField } from '../text-field/text-field';

@Component({
  selector: 'mr-string-list',
  imports: [Button, ItemActions, RemovedRow, TextField, TranslocoPipe],
  templateUrl: './string-list.html',
  styleUrl: './string-list.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class StringList {
  readonly items = model.required<DraftList<string>>();
  readonly itemName = input.required<string>();
  readonly addLabel = input.required<string>();
  readonly removedMessage = input.required<string>();
  readonly placeholder = input('');
  readonly errors = input<ReadonlyMap<string, string>>(new Map());

  protected readonly list = injectItemList(this.items);

  protected type(key: string, value: string): void {
    this.items.set(replaceItemValue(this.items(), key, value));
  }
}
