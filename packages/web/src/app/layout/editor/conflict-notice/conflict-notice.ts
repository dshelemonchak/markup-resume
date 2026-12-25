import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import type { ResumeContentDto } from '../../../api/resume-api';
import { Button } from '../../../ui/button/button';

@Component({
  selector: 'mr-conflict-notice',
  imports: [Button, TranslocoPipe],
  templateUrl: './conflict-notice.html',
  styleUrl: './conflict-notice.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ConflictNotice {
  readonly revision = input.required<number>();
  readonly author = input<ResumeContentDto['author'] | null>(null);
  readonly reload = output();
  readonly keep = output();
}
