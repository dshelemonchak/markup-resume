import { TestBed } from '@angular/core/testing';
import type { ResumeListItem } from '../resume-list-item';
import { DocumentHeader } from './document-header';
import type { PreviewMode } from '../preview-mode';

const CV: ResumeListItem = {
  slug: 'senior-angular',
  title: 'Senior Angular',
  subtitle: '',
  status: 'warning',
  pinned: false,
  tags: [],
};

async function render(resume: ResumeListItem | null, mode: PreviewMode = 'visual') {
  const fixture = TestBed.createComponent(DocumentHeader);
  fixture.componentRef.setInput('resume', resume);
  fixture.componentRef.setInput('mode', mode);
  await fixture.whenStable();
  return { fixture, root: fixture.nativeElement as HTMLElement };
}

function segment(root: HTMLElement, label: string): HTMLButtonElement {
  return [...root.querySelectorAll<HTMLButtonElement>('mr-segmented button')].find(
    (button) => button.textContent?.trim() === label,
  )!;
}

describe('DocumentHeader', () => {
  it('names the selected CV, and shows its file and status', async () => {
    const { root } = await render(CV);
    expect(root.querySelector('h1')?.textContent?.trim()).toBe('Senior Angular');
    expect(root.querySelector('.showing')?.textContent?.trim()).toBe('Showing senior-angular.html');
    expect(root.querySelector('.chip.warning')?.textContent?.trim()).toBe('Warnings');
    expect(root.querySelector('mr-glass-panel header')).not.toBeNull();
  });

  it('says the preview shows unsaved edits of a revision', async () => {
    const { fixture, root } = await render(CV);
    fixture.componentRef.setInput('draftOf', 9);
    await fixture.whenStable();
    expect(root.querySelector('.showing')?.textContent?.replace(/\s+/g, ' ').trim()).toBe(
      'Showing senior-angular@9 · unsaved edits',
    );
  });

  it('shows a placeholder when no CV is selected', async () => {
    const { root } = await render(null);
    expect(root.querySelector('h1')?.textContent?.trim()).toBe('No CV selected');
    expect(root.querySelector('.chip')).toBeNull();
  });

  it('switches the preview mode', async () => {
    const { fixture, root } = await render(CV);
    segment(root, 'ATS').click();
    await fixture.whenStable();
    expect(fixture.componentInstance.mode()).toBe('ats');
  });

  it('marks the current mode in the View group', async () => {
    const { root } = await render(CV, 'ats');
    expect(root.querySelector('[role="group"][aria-label="View"]')).not.toBeNull();
    expect(segment(root, 'ATS').getAttribute('aria-pressed')).toBe('true');
    expect(segment(root, 'Visual').getAttribute('aria-pressed')).toBe('false');
  });

  it('asks for an export, and waits while one runs', async () => {
    const { fixture, root } = await render(CV);
    let asked = 0;
    fixture.componentInstance.exportPdf.subscribe(() => asked++);
    const button = () => root.querySelector<HTMLButtonElement>('.export button')!;
    button().click();
    expect(asked).toBe(1);

    fixture.componentRef.setInput('exporting', true);
    await fixture.whenStable();
    expect(button().disabled).toBe(true);
    expect(button().textContent).toContain('Exporting');
  });

  it('cannot export without a selected CV', async () => {
    const { root } = await render(null);
    expect(root.querySelector<HTMLButtonElement>('.export button')!.disabled).toBe(true);
  });

  it('goes back to the CV list', async () => {
    const { fixture, root } = await render(CV);
    let back = 0;
    fixture.componentInstance.back.subscribe(() => back++);
    root.querySelector<HTMLButtonElement>('.phone-title button[aria-label="All CVs"]')!.click();
    expect(back).toBe(1);
  });

  it('offers to edit, marked while there are unsaved edits or a conflict', async () => {
    const { fixture, root } = await render(CV);
    let opened = 0;
    fixture.componentInstance.edit.subscribe(() => opened++);
    const button = () => root.querySelector<HTMLButtonElement>('.edit button')!;
    button().click();
    expect(opened).toBe(1);
    expect(button().textContent?.trim()).toBe('Edit');

    fixture.componentRef.setInput('draftState', 'unsaved');
    await fixture.whenStable();
    expect(button().textContent).toContain('unsaved changes');

    fixture.componentRef.setInput('draftState', 'conflict');
    await fixture.whenStable();
    expect(button().textContent).toContain('changed on the server');
    expect(root.querySelector('[role="status"].conflict-status')?.textContent).toContain(
      'changed on the server',
    );
  });
});
