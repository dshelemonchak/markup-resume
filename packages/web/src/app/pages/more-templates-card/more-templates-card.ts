import { ChangeDetectionStrategy, Component } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';

@Component({
  selector: 'mr-more-templates-card',
  imports: [TranslocoPipe],
  templateUrl: './more-templates-card.html',
  styleUrl: './more-templates-card.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class MoreTemplatesCard {}
