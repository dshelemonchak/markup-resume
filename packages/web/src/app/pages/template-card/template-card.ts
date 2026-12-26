import { ChangeDetectionStrategy, Component, computed, inject, input } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import { ResumeApi, type TemplateDto } from '../../api/resume-api';
import { DocumentCanvas } from '../../layout/document-canvas/document-canvas';
import { CopyBlock } from '../../ui/copy-block/copy-block';

const DESCRIBED_TEMPLATES: ReadonlySet<string> = new Set(['classic', 'formal', 'modern']);

/** t(templates.classic.title, templates.classic.description, templates.formal.title, templates.formal.description, templates.modern.title, templates.modern.description) */

@Component({
  selector: 'mr-template-card',
  imports: [CopyBlock, DocumentCanvas, TranslocoPipe],
  templateUrl: './template-card.html',
  styleUrl: './template-card.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class TemplateCard {
  private readonly api = inject(ResumeApi);

  readonly template = input.required<TemplateDto>();

  protected readonly url = computed(() => this.api.templateDocumentUrl(this.template().name));
  protected readonly described = computed(() => DESCRIBED_TEMPLATES.has(this.template().name));
}
