import { TestBed } from '@angular/core/testing';
import type { Application } from '../application';
import { ApplicationsTable } from './applications-table';

const APPLICATIONS: readonly Application[] = [
  {
    id: 'a',
    company: 'Company A',
    position: 'Senior Angular Developer',
    vacancyUrl: 'https://example.com/jobs/senior-angular',
    status: 'interview',
    sentRevision: 'angular-senior@7',
    hasLetter: true,
    updatedAt: '2026-11-09',
  },
  {
    id: 'c',
    company: 'Company C',
    position: 'Frontend Lead',
    vacancyUrl: 'https://example.com/jobs/frontend-lead',
    status: 'saved',
    sentRevision: null,
    hasLetter: false,
    updatedAt: '2026-11-08',
  },
];

async function render() {
  const fixture = TestBed.createComponent(ApplicationsTable);
  fixture.componentRef.setInput('applications', APPLICATIONS);
  fixture.componentRef.setInput('selectedId', 'a');
  await fixture.whenStable();
  const opened: string[] = [];
  fixture.componentInstance.openApplication.subscribe((application) => opened.push(application.id));
  const rows = (fixture.nativeElement as HTMLElement).querySelectorAll<HTMLTableRowElement>('tbody tr');
  return { rows, opened };
}

describe('ApplicationsTable', () => {
  it('opens an application on a click anywhere in its row, or on its button', async () => {
    const { rows, opened } = await render();
    rows.item(1).querySelector<HTMLElement>('.updated')!.click();
    rows.item(0).querySelector('button')!.click();
    expect(opened).toEqual(['c', 'a']);
  });

  it('marks the row shown in the details', async () => {
    const { rows } = await render();
    expect(rows.item(0).classList).toContain('selected');
    expect(rows.item(0).querySelector('button')?.getAttribute('aria-current')).toBe('true');
    expect(rows.item(1).classList).not.toContain('selected');
  });

  it('says when no CV is sent yet', async () => {
    const { rows } = await render();
    expect(rows.item(1).textContent).toContain('Not sent yet');
    expect(rows.item(1).querySelector('mr-revision-tag')).toBeNull();
  });
});
