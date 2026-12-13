import { ChangeDetectionStrategy, Component, input } from '@angular/core';

/** A CV revision as `slug@number`, in monospace: the link between an application and the exact CV sent. */
@Component({
  selector: 'mr-revision-tag',
  templateUrl: './revision-tag.html',
  styleUrl: './revision-tag.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class RevisionTag {
  readonly revision = input.required<string>();
}
