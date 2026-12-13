import { ChangeDetectionStrategy, Component, input, output, signal } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import type { ResumeListItem } from '../resume-list-item';
import { GlassPanel } from '../../ui/glass-panel/glass-panel';
import { NgbDropdown, NgbDropdownItem, NgbDropdownMenu, NgbDropdownToggle } from '@ng-bootstrap/ng-bootstrap';
import { Button } from '../../ui/button/button';
import { DummyMark } from '../../ui/dummy-mark/dummy-mark';

/** One CV row in the sidebar. Display only for now; hover actions and rename come later. */
@Component({
  selector: 'mr-sidebar-item',
  imports: [
    Button,
    DummyMark,
    GlassPanel,
    NgbDropdown,
    NgbDropdownItem,
    NgbDropdownMenu,
    NgbDropdownToggle,
    TranslocoPipe,
  ],
  templateUrl: './sidebar-item.html',
  styleUrl: './sidebar-item.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SidebarItem {
  readonly item = input.required<ResumeListItem>();
  readonly selected = input(false);
  readonly selectResume = output<string>();
  readonly togglePinResume = output<void>();

  /** The actions menu is open: its button stays visible after the pointer leaves the row. */
  protected readonly menuOpen = signal(false);

  onTogglePinResume(): void {
    this.togglePinResume.emit();
  }
}
