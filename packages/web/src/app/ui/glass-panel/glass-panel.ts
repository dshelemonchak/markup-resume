import { NgTemplateOutlet } from '@angular/common';
import { ChangeDetectionStrategy, Component, input } from '@angular/core';

export type GlassPanelVariant = 'panel' | 'compact' | 'flat';

/** The element the panel is drawn as, so a sidebar stays an <aside> and a toolbar a <header> for screen readers. */
export type GlassPanelElement = 'div' | 'aside' | 'header' | 'footer' | 'section';

/**
 * Frosted-glass surface (DESIGN.md, Glass): the single source of the glass look for every panel of the UI.
 * It only draws the surface; the content brings its own layout and padding in a wrapper of its own:
 *   <mr-glass-panel element="aside" [label]="…"><div class="sidebar">…</div></mr-glass-panel>
 * The surface fills the panel's element, so a parent sizes it through its own class on <mr-glass-panel>.
 */
@Component({
  selector: 'mr-glass-panel',
  imports: [NgTemplateOutlet],
  templateUrl: './glass-panel.html',
  styleUrl: './glass-panel.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class GlassPanel {
  readonly variant = input<GlassPanelVariant>('panel');
  readonly element = input<GlassPanelElement>('div');
  /** The accessible name of the panel's element. */
  readonly label = input<string | null>(null);
  /** The id of the heading that names the panel's element. */
  readonly labelledBy = input<string | null>(null);
}
