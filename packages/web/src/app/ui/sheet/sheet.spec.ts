import { TestBed } from '@angular/core/testing';
import { PHONE } from '../breakpoints';
import { Sheet } from './sheet';

/** jsdom has neither media queries nor dialogs that know modal from not; these record which way it was shown. */
let shownModal: boolean | null = null;

function onPhone(phone: boolean): void {
  window.matchMedia = (query: string) =>
    ({ matches: query === PHONE && phone, media: query }) as MediaQueryList;
}

describe('Sheet', () => {
  beforeAll(() => {
    Object.assign(HTMLDialogElement.prototype, {
      show(this: HTMLDialogElement) {
        this.open = true;
        shownModal = false;
      },
      showModal(this: HTMLDialogElement) {
        this.open = true;
        shownModal = true;
      },
      // As in a browser, the close event comes after the current task, not inside close().
      close(this: HTMLDialogElement) {
        this.open = false;
        queueMicrotask(() => this.dispatchEvent(new Event('close')));
      },
    });
  });

  async function render() {
    const fixture = TestBed.createComponent(Sheet);
    fixture.componentRef.setInput('label', 'Company A');
    await fixture.whenStable();
    const root = fixture.nativeElement as HTMLElement;
    let closed = 0;
    fixture.componentInstance.closed.subscribe(() => closed++);
    const grabber = root.querySelector<HTMLButtonElement>('.grabber button')!;
    return { fixture, dialog: root.querySelector('dialog')!, grabber, closedCount: () => closed };
  }

  it('opens on a phone as a bar that names what it holds and leaves the page usable', async () => {
    onPhone(true);
    const { fixture, dialog, grabber } = await render();
    fixture.componentInstance.open();
    await fixture.whenStable();
    expect(dialog.open).toBe(true);
    expect(shownModal).toBe(false);
    expect(dialog.classList).toContain('collapsed');
    expect(dialog.getAttribute('closedby')).toBe('none');
    expect(grabber.textContent).toContain('Company A');
    expect(grabber.textContent).toContain('Expand to full screen');
  });

  it('expands on a tap into a modal over the receding app, and collapses on the next', async () => {
    onPhone(true);
    const { fixture, dialog, grabber, closedCount } = await render();
    fixture.componentInstance.open();
    grabber.click();
    await fixture.whenStable();
    expect(shownModal).toBe(true);
    expect(dialog.classList).not.toContain('collapsed');
    expect(document.documentElement.classList).toContain('mr-sheet-raised');
    expect(grabber.textContent).toContain('Collapse');

    grabber.click();
    await fixture.whenStable();
    expect(shownModal).toBe(false);
    expect(dialog.classList).toContain('collapsed');
    expect(document.documentElement.classList).not.toContain('mr-sheet-raised');
    expect(closedCount()).toBe(0);
  });

  it('opens on a tablet as a modal drawer', async () => {
    onPhone(false);
    const { fixture, dialog } = await render();
    fixture.componentInstance.open();
    await fixture.whenStable();
    expect(shownModal).toBe(true);
    expect(dialog.getAttribute('closedby')).toBe('any');
    expect(document.documentElement.classList).not.toContain('mr-sheet-raised');
  });

  it('tells when it closed', async () => {
    onPhone(true);
    const { fixture, dialog, closedCount } = await render();
    fixture.componentInstance.open();
    fixture.componentInstance.close();
    await fixture.whenStable();
    expect(dialog.open).toBe(false);
    expect(closedCount()).toBe(1);
  });

  it('docked, shows its content in the page, and goes back to a closed sheet', async () => {
    onPhone(false);
    const { fixture, dialog, closedCount } = await render();
    fixture.componentInstance.open();
    fixture.componentRef.setInput('docked', true);
    await fixture.whenStable();
    expect(dialog.open).toBe(true);
    expect(dialog.getAttribute('role')).toBe('none');
    expect(dialog.querySelector('.grabber')).toBeNull();
    expect(fixture.componentInstance.isOpen()).toBe(false);

    fixture.componentRef.setInput('docked', false);
    await fixture.whenStable();
    expect(dialog.open).toBe(false);
    expect(closedCount()).toBe(0);
  });
});
