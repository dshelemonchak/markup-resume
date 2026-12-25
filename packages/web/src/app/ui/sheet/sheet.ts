import { DOCUMENT } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  type ElementRef,
  afterRenderEffect,
  computed,
  effect,
  inject,
  input,
  output,
  signal,
  untracked,
  viewChild,
} from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import { PHONE, injectMediaQuery } from '../breakpoints';
import { Button } from '../button/button';
import { positionAfterSwipe, type SheetPosition, SWIPE_MIN_PX } from '../sheet-position';

/** On <html> while the sheet is expanded on a phone: the app behind it recedes (styles.scss). */
const RAISED_CLASS = 'mr-sheet-raised';

/**
 * A panel for details on screens without room beside the content.
 * On a tablet: a modal drawer from the right.
 * On a phone: a sheet with two states. It opens collapsed, a bar as tall as the header that names what it holds,
 * and the page above stays usable. Expanded, it covers almost the whole screen as a modal while the app behind
 * recedes, as behind an iOS page sheet. A tap on the grabber or a swipe up expands it; a tap or a swipe down
 * collapses it, and a swipe down on the bar closes it.
 */
@Component({
  selector: 'mr-sheet',
  imports: [Button, TranslocoPipe],
  templateUrl: './sheet.html',
  styleUrl: './sheet.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Sheet {
  /** What the sheet holds: the dialog's name and the title of the collapsed bar. */
  readonly label = input.required<string>();
  readonly docked = input(false);
  /** The sheet closed, by any means. */
  readonly closed = output();

  protected readonly position = signal<SheetPosition>('collapsed');
  /** The collapsed bar leaves the page usable, so it is not modal and a click outside does not close it. */
  protected readonly isBar = computed(() => this.onPhone() && this.position() === 'collapsed');
  private readonly onPhone = injectMediaQuery(PHONE);
  private readonly shown = signal(false);
  readonly isOpen = this.shown.asReadonly();
  private wasDocked = false;
  private swipeStartY: number | null = null;
  private swiped = false;

  private readonly dialog = viewChild.required<ElementRef<HTMLDialogElement>>('dialog');

  constructor() {
    const root = inject(DOCUMENT).documentElement;
    effect(() => {
      root.classList.toggle(RAISED_CLASS, this.shown() && this.onPhone() && this.position() === 'expanded');
    });
    afterRenderEffect(() => {
      const docked = this.docked();
      this.onPhone();
      untracked(() => this.place(docked));
    });
    inject(DestroyRef).onDestroy(() => {
      root.classList.remove(RAISED_CLASS);
    });
  }

  open(position: SheetPosition = 'collapsed'): void {
    this.onPhone.set(window.matchMedia(PHONE).matches);
    this.moveTo(position);
  }

  close(): void {
    this.dialog().nativeElement.close();
  }

  private place(docked: boolean): void {
    const dialog = this.dialog().nativeElement;
    if (docked) {
      if (this.shown()) {
        dialog.close();
        this.shown.set(false);
      }
      dialog.setAttribute('open', '');
    } else if (this.wasDocked) {
      dialog.removeAttribute('open');
    } else if (this.shown()) {
      this.moveTo(this.position());
    }
    this.wasDocked = docked;
  }

  /** A dialog cannot turn modal while open, so it is closed and shown again the other way. */
  private moveTo(position: SheetPosition): void {
    this.position.set(position);
    this.shown.set(true);
    const dialog = this.dialog().nativeElement;
    if (dialog.open) {
      dialog.close();
    }
    if (this.isBar()) {
      dialog.show();
    } else {
      dialog.showModal();
    }
  }

  /** The close event comes after the dialog is shown again when it only changes state, so that one is skipped. */
  protected onClose(): void {
    if (this.dialog().nativeElement.open) {
      return;
    }
    this.shown.set(false);
    this.closed.emit();
  }

  protected startSwipe(event: PointerEvent): void {
    this.swipeStartY = event.clientY;
    (event.currentTarget as HTMLElement).setPointerCapture(event.pointerId);
  }

  protected endSwipe(event: PointerEvent): void {
    if (this.swipeStartY === null) {
      return;
    }
    const distance = event.clientY - this.swipeStartY;
    this.swipeStartY = null;
    this.swiped = Math.abs(distance) >= SWIPE_MIN_PX;
    if (!this.swiped) {
      return;
    }
    const position = positionAfterSwipe(this.position(), distance);
    if (position) {
      this.moveTo(position);
    } else {
      this.close();
    }
  }

  protected cancelSwipe(): void {
    this.swipeStartY = null;
  }

  /** The click that ends a swipe is not a tap: the swipe already moved the sheet. */
  protected toggle(): void {
    if (this.swiped) {
      this.swiped = false;
      return;
    }
    this.moveTo(this.position() === 'expanded' ? 'collapsed' : 'expanded');
  }
}
