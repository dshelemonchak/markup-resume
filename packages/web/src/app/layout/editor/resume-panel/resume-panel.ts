import { ChangeDetectionStrategy, Component, computed, input, linkedSignal, viewChild } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import { WIDE_SCREEN, injectMediaQuery } from '../../../ui/breakpoints';
import { Button } from '../../../ui/button/button';
import { GlassPanel } from '../../../ui/glass-panel/glass-panel';
import { Sheet } from '../../../ui/sheet/sheet';
import { ResumeEditor } from '../resume-editor/resume-editor';

@Component({
  selector: 'mr-resume-panel',
  imports: [Button, GlassPanel, ResumeEditor, Sheet, TranslocoPipe],
  templateUrl: './resume-panel.html',
  styleUrl: './resume-panel.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ResumePanel {
  readonly slug = input.required<string>();

  protected readonly wide = injectMediaQuery(WIDE_SCREEN);
  private readonly sheet = viewChild(Sheet);
  protected readonly editor = viewChild(ResumeEditor);
  readonly opened = computed(() => this.sheet()?.isOpen() ?? false);
  protected readonly editorNeeded = linkedSignal<boolean, boolean>({
    source: () => this.wide() || this.opened(),
    computation: (visible, previous) => visible || (previous?.value ?? false),
  });

  open(): void {
    if (!this.wide()) {
      this.sheet()?.open('expanded');
    }
  }

  close(): void {
    if (this.opened()) {
      this.sheet()?.close();
    }
  }
}
