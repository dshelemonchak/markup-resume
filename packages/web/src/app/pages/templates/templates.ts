import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import { ResumeApi } from '../../api/resume-api';
import { Button } from '../../ui/button/button';
import { MoreTemplatesCard } from '../more-templates-card/more-templates-card';
import { TemplateCard } from '../template-card/template-card';

@Component({
  selector: 'mr-templates',
  imports: [Button, MoreTemplatesCard, TemplateCard, TranslocoPipe],
  templateUrl: './templates.html',
  styleUrl: './templates.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Templates {
  protected readonly templates = inject(ResumeApi).templates();
}
