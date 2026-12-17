import { TestBed } from '@angular/core/testing';
import type { Application } from '../application';
import { anApplication } from '../application-fixture';
import { ApplicationDetails } from './application-details';

const SENT = anApplication();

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
    expect(root.querySelector('.revision-line a')).toBeNull();
    expect(root.querySelector('select')?.value).toBe('interview');
    expect(root.querySelector('.revision')?.textContent?.trim()).toBe('angular-senior@7');
    expect(root.querySelector('[aria-label="Close details"]')).toBeNull();
  });

  it('says nothing is sent yet when no revision is recorded', async () => {
    const { root } = await render({ ...SENT, status: 'saved', sentRevision: null });
    expect(root.querySelector('.revision')).toBeNull();
    expect(root.querySelector('.nothing-sent')?.textContent).toContain('Nothing sent yet.');
  });

  it('shows the extra fields that are filled and nothing for null ones', async () => {
    const { root } = await render(
      anApplication({ stack: 'Angular, Java', salaryText: '5000 EUR', nextStep: 'Call on Monday' }),
    );
    const labels = [...root.querySelectorAll('.field')].map((field) => field.textContent);
    expect(labels.some((text) => text?.includes('Stack') && text.includes('Angular, Java'))).toBe(true);
    expect(labels.some((text) => text?.includes('Salary') && text.includes('5000 EUR'))).toBe(true);
    expect(labels.some((text) => text?.includes('Next step'))).toBe(true);
    expect(root.textContent).not.toContain('Comment');
    expect(root.textContent).not.toContain('null');
  });

  it('has no vacancy link and a "No company" heading when those are null', async () => {
    const { root } = await render(anApplication({ company: null, position: null, vacancyUrl: null }));
    expect(root.querySelector('.vacancy')).toBeNull();
    expect(root.querySelector('h2')?.textContent?.trim()).toBe('No company');
    expect(root.textContent).not.toContain('null');
  });

  it('keeps the revision as plain text, without its actions, when the CV is deleted', async () => {
    const { root } = await render(anApplication({ resumeDeleted: true }));
    expect(root.querySelector('.revision')?.textContent?.trim()).toBe('angular-senior@7');
    expect(root.querySelector('.revision-line')?.textContent).toContain('this CV was deleted');
    expect(root.querySelector('.sent a, .sent mr-button')).toBeNull();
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
