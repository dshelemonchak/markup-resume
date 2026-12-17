import type { Application } from './application';

export function anApplication(overrides: Partial<Application> = {}): Application {
  return {
    id: 'a',
    company: 'Company A',
    position: 'Senior Angular Developer',
    vacancyUrl: 'https://example.com/jobs/senior-angular',
    status: 'interview',
    sentRevision: 'angular-senior@7',
    resumeDeleted: false,
    hasLetter: true,
    appliedAt: '2026-11-09T10:00:00.000Z',
    updatedAt: '2026-11-09T10:00:00.000Z',
    stack: null,
    salaryText: null,
    employmentNote: null,
    nextStep: null,
    comment: null,
    ...overrides,
  };
}
