import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core';
import { RouterLink, RouterLinkActive } from '@angular/router';
import { TranslocoPipe } from '@jsverse/transloco';
import { Button } from '../../ui/button/button';
import type { ClaudeStatus } from '../claude-status';
import { MAIN_NAV } from '../main-nav';

/**
 * Global header of the signed-in pages: the mark and the app name, the main navigation, Claude's connection,
 * which also opens the way to connect it, and the account link.
 * The current page is marked by the router (aria-current="page").
 */
@Component({
  selector: 'mr-app-header',
  imports: [Button, RouterLink, RouterLinkActive, TranslocoPipe],
  templateUrl: './app-header.html',
  styleUrl: './app-header.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AppHeader {
  /** The signed-in user's name; null while unknown or signed out. */
  readonly userName = input<string | null>(null);
  readonly claude = input<ClaudeStatus>({
    connected: false,
    label: 'Connect Claude',
    description: 'Connect Claude',
    lastUsed: null,
  });
  readonly connectClaude = output();

  protected readonly links = MAIN_NAV;

  /** Up to two initials of the user's name for the account link, or null to show an icon instead. */
  protected readonly initials = computed(() => {
    const words = this.userName()?.trim().split(/\s+/).filter(Boolean) ?? [];
    return words.length
      ? words
          .slice(0, 2)
          .map((word) => word.charAt(0).toUpperCase())
          .join('')
      : null;
  });
}
