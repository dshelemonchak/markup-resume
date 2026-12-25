import { TestBed } from '@angular/core/testing';
import { FormSection } from './form-section';

describe('FormSection', () => {
  it('starts collapsed with a summary and expands on the heading button', async () => {
    const fixture = TestBed.createComponent(FormSection);
    fixture.componentRef.setInput('title', 'Person');
    fixture.componentRef.setInput('summary', 'Alex');
    await fixture.whenStable();
    const root = fixture.nativeElement as HTMLElement;
    const toggle = root.querySelector('button')!;
    const body = root.querySelector<HTMLElement>('.body')!;

    expect(toggle.getAttribute('aria-expanded')).toBe('false');
    expect(body.hidden).toBe(true);
    expect(root.querySelector('.summary')!.textContent).toBe('Alex');

    toggle.click();
    fixture.componentRef.setInput('summary', 'Sam');
    await fixture.whenStable();
    expect(toggle.getAttribute('aria-expanded')).toBe('true');
    expect(body.hidden).toBe(false);
    expect(root.querySelector('.summary')).toBeNull();
  });

  it('describes the toggle with the section error', async () => {
    const fixture = TestBed.createComponent(FormSection);
    fixture.componentRef.setInput('title', 'Summary');
    fixture.componentRef.setInput('error', 'Not accepted');
    await fixture.whenStable();
    const root = fixture.nativeElement as HTMLElement;

    const id = root.querySelector('button')!.getAttribute('aria-describedby');
    expect(root.querySelector(`#${id}`)!.textContent.trim()).toBe('Not accepted');
  });

  it('edits its title while open and keeps the focus on the toggle', async () => {
    const fixture = TestBed.createComponent(FormSection);
    fixture.componentRef.setInput('title', 'Summary');
    fixture.componentRef.setInput('titleLabel', 'Section title');
    await fixture.whenStable();
    const root = fixture.nativeElement as HTMLElement;
    const toggle = root.querySelector('button')!;
    document.body.append(root);
    toggle.focus();

    toggle.click();
    await fixture.whenStable();
    expect(document.activeElement).toBe(toggle);
    const title = root.querySelector('input')!;
    title.value = 'About';
    title.dispatchEvent(new Event('input'));
    await fixture.whenStable();

    expect(fixture.componentInstance.title()).toBe('About');
    root.remove();
  });
});
