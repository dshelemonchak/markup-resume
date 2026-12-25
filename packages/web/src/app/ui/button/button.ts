import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';

/**
 * - primary: the one main action of a screen;
 * - secondary: a raised light button, for every other action;
 * - ghost: no surface until hovered, for icon buttons in bars and dialogs;
 * - chip: a toggle in a row of filters;
 * - segment: a part of `<mr-segmented>`, raised while it is pressed;
 * - link: looks like a link, for a minor action inside text or a footer line;
 * - plain: no look of its own, for a whole row or card that opens something.
 */
export type ButtonVariant = 'primary' | 'secondary' | 'ghost' | 'link' | 'chip' | 'segment' | 'plain';

const VARIANT_CLASSES: Readonly<Record<ButtonVariant, string>> = {
  primary: 'btn btn-primary',
  secondary: 'btn btn-outline-secondary',
  ghost: 'btn btn-ghost',
  link: 'btn btn-link',
  chip: 'chip',
  segment: 'segment',
  plain: 'plain',
};

/**
 * The app's button: a native <button> in the look of its variant (DESIGN.md, Buttons), at least 44 px tall.
 * Clicks bubble out of it, so (click) goes on <mr-button> itself.
 */
@Component({
  selector: 'mr-button',
  templateUrl: './button.html',
  styleUrl: './button.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Button {
  readonly variant = input<ButtonVariant>('secondary');
  readonly type = input<'button' | 'submit'>('button');
  readonly disabled = input(false);
  /** The accessible name of a button that shows only an icon. */
  readonly label = input<string | null>(null);
  /** On or off, for a toggle; null for a button that only acts. */
  readonly pressed = input<boolean | null>(null);
  /** Marks the item shown now, for a button that picks one of a list. */
  readonly current = input<boolean | null>(null);
  readonly describedby = input<string | null>(null);
  readonly expanded = input<boolean | null>(null);
  readonly haspopup = input<'dialog' | 'menu' | null>(null);
  /** Takes the full width of its container, as the button of a row or a card does. */
  readonly fullWidth = input(false);

  protected readonly classes = computed(() => VARIANT_CLASSES[this.variant()]);
}
