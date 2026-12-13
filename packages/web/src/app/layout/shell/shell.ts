import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { RouterOutlet } from '@angular/router';
import { ResumeApi } from '../../api/resume-api';
import { AppHeader } from '../app-header/app-header';
import { ClaudeConnection } from '../claude-connection';
import { ConnectClaude } from '../connect-claude/connect-claude';
import { TabBar } from '../tab-bar/tab-bar';

/**
 * Frame of the signed-in pages: the flat app background, the global header, the page under it, and on a phone
 * the tab bar of the main navigation at the bottom. Claude's status in the header opens the way to connect it.
 * The landing page has its own layout and does not use it.
 */
@Component({
  selector: 'mr-shell',
  imports: [AppHeader, ConnectClaude, RouterOutlet, TabBar],
  templateUrl: './shell.html',
  styleUrl: './shell.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Shell {
  private readonly api = inject(ResumeApi);
  protected readonly claude = inject(ClaudeConnection);

  protected readonly userName = computed(() =>
    this.api.currentUser.hasValue() ? this.api.currentUser.value().name : null,
  );
}
