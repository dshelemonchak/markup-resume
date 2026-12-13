import { DestroyRef, Injectable, computed, inject, signal } from '@angular/core';
import { ResumeApi } from '../api/resume-api';
import { injectTranslate } from '../i18n/i18n';
import { claudeSessionLines, claudeStatus } from './claude-status';

/**
 * Claude's connection, ready to show: the status in the global header and the sessions in the connect dialog.
 * Ticks every 30 s so that "2 min ago" stays current.
 */
@Injectable({ providedIn: 'root' })
export class ClaudeConnection {
  private readonly api = inject(ResumeApi);
  private readonly translate = injectTranslate();
  private readonly now = signal(new Date());
  private readonly sessions = computed(() =>
    this.api.claudeSessions.hasValue() ? this.api.claudeSessions.value() : [],
  );

  readonly status = computed(() => claudeStatus(this.sessions(), this.now(), this.translate));
  readonly sessionLines = computed(() => claudeSessionLines(this.sessions(), this.now(), this.translate));

  constructor() {
    const clock = setInterval(() => this.now.set(new Date()), 30_000);
    inject(DestroyRef).onDestroy(() => clearInterval(clock));
  }
}
