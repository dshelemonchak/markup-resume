import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import {
  NgbDropdown,
  NgbDropdownButtonItem,
  NgbDropdownItem,
  NgbDropdownMenu,
  NgbDropdownToggle,
} from '@ng-bootstrap/ng-bootstrap';
import { Button } from '../../button/button';
import { GlassPanel } from '../../glass-panel/glass-panel';

@Component({
  selector: 'mr-item-actions',
  imports: [
    Button,
    GlassPanel,
    NgbDropdown,
    NgbDropdownButtonItem,
    NgbDropdownItem,
    NgbDropdownMenu,
    NgbDropdownToggle,
    TranslocoPipe,
  ],
  templateUrl: './item-actions.html',
  styleUrl: './item-actions.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ItemActions {
  readonly name = input.required<string>();
  readonly first = input(false);
  readonly last = input(false);
  readonly menuOnlyOnTouch = input(false);
  readonly moved = output<-1 | 1>();
  readonly removed = output<void>();
}
