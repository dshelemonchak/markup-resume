import { ChangeDetectionStrategy, Component, type ElementRef, input, viewChild } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import { Button } from '../button/button';

let nextId = 0;

/**
 * A modal dialog of the app: a titled card over a dimmed page, with a close button. A native <dialog>:
 * focus stays inside, Escape closes it, and a click outside does too where the browser supports closedby.
 * The content, actions included, is projected; its parent opens and closes it through open() and close().
 */
@Component({
  selector: 'mr-dialog',
  imports: [Button, TranslocoPipe],
  templateUrl: './dialog.html',
  styleUrl: './dialog.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Dialog {
  readonly heading = input.required<string>();
  readonly size = input<'normal' | 'wide'>('normal');

  protected readonly headingId = `dialog-title-${nextId++}`;

  private readonly dialog = viewChild.required<ElementRef<HTMLDialogElement>>('dialog');

  open(): void {
    this.dialog().nativeElement.showModal();
  }

  isOpen(): boolean {
    return this.dialog().nativeElement.open;
  }

  close(): void {
    this.dialog().nativeElement.close();
  }
}
