import { Injectable, computed, inject, signal } from '@angular/core';
import { injectTranslate } from '../../i18n/i18n';
import { ResumeDrafts } from '../resume-draft/resume-draft';
import { type FieldProblem, openProblems } from './resume-problems';
import { ResumeSaving } from './resume-saving';

/** t(fieldError.field.title, fieldError.field.template, fieldError.field.name, fieldError.field.headline) */
/** t(fieldError.field.contactLabel, fieldError.field.contactKind, fieldError.field.contactLink) */
/** t(fieldError.field.section, fieldError.field.sectionTitle, fieldError.field.paragraph, fieldError.field.language) */
/** t(fieldError.field.groupHeading, fieldError.field.skill, fieldError.field.schoolName, fieldError.field.degreeName) */
/** t(fieldError.field.employerName, fieldError.field.projectName, fieldError.field.fromDate) */
/** t(fieldError.field.toDate, fieldError.field.role, fieldError.field.domain, fieldError.field.achievement, fieldError.field.stack) */
/** t(fieldError.required, fieldError.link-not-allowed, fieldError.unknown-template) */
/** t(fieldError.invalid, fieldError.one, fieldError.many) */
@Injectable({ providedIn: 'root' })
export class ResumeFieldErrors {
  private readonly resumeDrafts = inject(ResumeDrafts);
  private readonly resumeSaving = inject(ResumeSaving);
  private readonly translate = injectTranslate();

  readonly slug = signal<string | null>(null);

  readonly open = computed<readonly FieldProblem[]>(() => {
    const slug = this.slug();
    if (slug === null) {
      return [];
    }
    const draft = this.resumeDrafts.draft(slug);
    const problem = this.resumeSaving.state(slug).problem;
    return draft && problem?.kind === 'invalid' ? openProblems(draft, problem.fields) : [];
  });

  readonly messages = computed<ReadonlyMap<string, string>>(
    () => new Map(this.open().map((problem) => [problem.id, this.message(problem)])),
  );

  of(key: string, field = ''): string | null {
    return this.messages().get(field ? `${key}/${field}` : key) ?? null;
  }

  summary(section: string): string | null {
    const problems = this.open().filter((problem) => problem.section === section);
    const [first] = problems;
    if (!first) {
      return null;
    }
    const message = this.message(first).replace(/^\p{Lu}(?!\p{Lu})/u, (letter) => letter.toLowerCase());
    const count = problems.length;
    return this.translate(count === 1 ? 'fieldError.one' : 'fieldError.many', { count, message });
  }

  private message({ code, label }: FieldProblem): string {
    const known = ['required', 'link-not-allowed', 'unknown-template'];
    return this.translate(`fieldError.${known.includes(code) ? code : 'invalid'}`, {
      field: this.translate(`fieldError.field.${label}`),
    });
  }
}
