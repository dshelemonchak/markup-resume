import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import type { SaveProblem } from '../../resume-saving/resume-saving';

@Component({
  selector: 'mr-save-problem',
  imports: [TranslocoPipe],
  templateUrl: './save-problem.html',
  styleUrl: './save-problem.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SaveProblemLine {
  readonly problem = input.required<SaveProblem>();
  readonly revision = input.required<number>();
}
