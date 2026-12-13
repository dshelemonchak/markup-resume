import { ChangeDetectionStrategy, Component } from '@angular/core';
import { RouterLink, RouterLinkActive } from '@angular/router';
import { TranslocoPipe } from '@jsverse/transloco';
import { MAIN_NAV } from '../main-nav';

/**
 * The main navigation of a phone, at the bottom of the screen within thumb reach: an icon and a label per page.
 * The current page is marked by the router (aria-current="page").
 */
@Component({
  selector: 'mr-tab-bar',
  imports: [RouterLink, RouterLinkActive, TranslocoPipe],
  templateUrl: './tab-bar.html',
  styleUrl: './tab-bar.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class TabBar {
  protected readonly links = MAIN_NAV;
}
