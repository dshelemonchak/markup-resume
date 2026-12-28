import { Component, signal, viewChild } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Dialog } from './dialog';

@Component({
  imports: [Dialog],
  template: `<mr-dialog heading="Export failed" [size]="size()"
    ><p class="content-line">Try again.</p></mr-dialog
  >`,
})
class Host {
  readonly size = signal<'normal' | 'wide'>('normal');
  readonly dialog = viewChild.required(Dialog);
}

describe('Dialog', () => {
  // jsdom has no modal dialogs.
  beforeAll(() => {
    Object.assign(HTMLDialogElement.prototype, {
      showModal(this: HTMLDialogElement) {
        this.open = true;
      },
      close(this: HTMLDialogElement) {
        this.open = false;
      },
    });
  });

  async function render() {
    const fixture = TestBed.createComponent(Host);
    await fixture.whenStable();
    const root = fixture.nativeElement as HTMLElement;
    return { fixture, root, dialog: root.querySelector('dialog')! };
  }

  it('is named by its title and holds the content', async () => {
    const { root, dialog } = await render();
    const title = root.querySelector('h2')!;
    expect(title.textContent?.trim()).toBe('Export failed');
    expect(dialog.getAttribute('aria-labelledby')).toBe(title.id);
    expect(dialog.querySelector('.content-line')?.textContent).toBe('Try again.');
  });

  it('is wide on demand', async () => {
    const { fixture, dialog } = await render();
    expect(dialog.classList).not.toContain('wide');
    fixture.componentInstance.size.set('wide');
    await fixture.whenStable();
    expect(dialog.classList).toContain('wide');
  });

  it('opens as a modal and closes from its close button', async () => {
    const { fixture, dialog } = await render();
    fixture.componentInstance.dialog().open();
    expect(dialog.open).toBe(true);
    dialog.querySelector<HTMLButtonElement>('[aria-label="Close"]')!.click();
    expect(dialog.open).toBe(false);
  });
});
