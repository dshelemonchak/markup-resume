import { TestBed } from '@angular/core/testing';
import { SignOutWarning } from './sign-out-warning';

describe('SignOutWarning', () => {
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

  it.each([
    ['keep', 0],
    ['discard', 1],
  ])('closes on %s and confirms only a discard', async (action, confirmations) => {
    const fixture = TestBed.createComponent(SignOutWarning);
    let confirmed = 0;
    fixture.componentInstance.confirmed.subscribe(() => confirmed++);
    fixture.componentInstance.open();
    await fixture.whenStable();
    const root = fixture.nativeElement as HTMLElement;

    root.querySelector<HTMLButtonElement>(`.${action} button`)!.click();

    expect(root.querySelector('dialog')!.open).toBe(false);
    expect(confirmed).toBe(confirmations);
  });
});
