import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  Injector,
  afterNextRender,
  computed,
  inject,
  input,
  model,
} from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import {
  type DraftList,
  insertItem,
  itemRows,
  moveItem,
  removeItem,
  replaceItemValue,
  restoreItem,
} from '../../../layout/resume-draft/resume-draft-list';
import { Button } from '../../button/button';
import { ItemActions } from '../item-actions/item-actions';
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

  private readonly injector = inject(Injector);
  private readonly element = inject<ElementRef<HTMLElement>>(ElementRef);

  protected readonly rows = computed(() => itemRows(this.items()));

  protected type(key: string, value: string): void {
    this.items.set(replaceItemValue(this.items(), key, value));
  }

  protected add(): void {
    const items = insertItem(this.items(), '');
    this.items.set(items);
    this.focusAfterRender(items.at(-1)!.key, 'textarea');
  }

  protected remove(key: string): void {
    this.items.set(removeItem(this.items(), key));
    this.focusAfterRender(key, 'button');
  }

  protected restore(key: string): void {
    this.items.set(restoreItem(this.items(), key));
    this.focusAfterRender(key, 'textarea');
  }

  protected move(key: string, step: -1 | 1): void {
    this.items.set(moveItem(this.items(), key, step));
    this.focusAfterRender(key, '.more');
  }

  private focusAfterRender(key: string, selector: string): void {
    afterNextRender(
      () => this.element.nativeElement.querySelector<HTMLElement>(`[data-key="${key}"] ${selector}`)?.focus(),
      { injector: this.injector },
    );
  }
}
