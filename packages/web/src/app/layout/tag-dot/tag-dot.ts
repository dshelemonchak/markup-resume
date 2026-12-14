import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import type { ResumeTag } from '../resume-list-item';

/** A small dot in the colour of a tag; grey for no tag. Decorative: whoever shows it names the tag in text. */
@Component({
  selector: 'mr-tag-dot',
  templateUrl: './tag-dot.html',
  styleUrl: './tag-dot.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class TagDot {
  readonly tag = input<ResumeTag | null>(null);
}
