import { TestBed } from '@angular/core/testing';
import type { Application } from '../application';
import { ApplicationDetails } from './application-details';

const SENT: Application = {
  id: 'a',
  company: 'Company A',
  position: 'Senior Angular Developer',
  vacancyUrl: 'https://example.com/jobs/senior-angular',
  status: 'interview',
  sentRevision: 'angular-senior@7',
  hasLetter: true,
  updatedAt: '2026-11-09',
};

async function render(application: Application, closable = false) {
  const fixture = TestBed.createComponent(ApplicationDetails);
  fixture.componentRef.setInput('application', application);
  fixture.componentRef.setInput('closable', closable);
  await fixture.whenStable();
  return { fixture, root: fixture.nativeElement as HTMLElement };
}

describe('ApplicationDetails', () => {
  it('shows the vacancy, the status and the revision sent', async () => {
    const { root } = await render(SENT);
    expect(root.querySelector('h2')?.textContent?.trim()).toBe('Company A');
    expect(root.querySelector('mr-application-status-chip')?.textContent?.trim()).toBe('Interview');
    expect(root.querySelector('.vacancy')?.getAttribute('href')).toBe(SENT.vacancyUrl);
    expect(root.querySelector('select')?.value).toBe('interview');
    expect(root.querySelector('.revision')?.textContent?.trim()).toBe('angular-senior@7');
    expect(root.querySelector('[aria-label="Close details"]')).toBeNull();
  });

  it('says nothing is sent yet when no revision is recorded', async () => {
    const { root } = await render({ ...SENT, status: 'saved', sentRevision: null });
    expect(root.querySelector('.revision')).toBeNull();
    expect(root.querySelector('.nothing-sent')?.textContent).toContain('Nothing sent yet.');
  });

  it('labels its own fields, so two of them can share a page', async () => {
    const first = await render(SENT);
    const second = await render(SENT);
    const statusId = (root: HTMLElement) => root.querySelector('select')!.id;
    expect(statusId(first.root)).not.toBe(statusId(second.root));
    expect(first.root.querySelector(`label[for="${statusId(first.root)}"]`)).not.toBeNull();
  });

  it('asks to close from its close button', async () => {
    const { fixture, root } = await render(SENT, true);
    let closed = false;
    fixture.componentInstance.closeDetails.subscribe(() => (closed = true));
    root.querySelector<HTMLButtonElement>('[aria-label="Close details"]')!.click();
    expect(closed).toBe(true);
  });
});
