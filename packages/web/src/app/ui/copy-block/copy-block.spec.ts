import { TestBed } from '@angular/core/testing';
import { CopyBlock } from './copy-block';

describe('CopyBlock', () => {
  // jsdom has no clipboard; each test puts in its own.
  function stubClipboard(writeText: (text: string) => Promise<void>) {
    Object.defineProperty(navigator, 'clipboard', { value: { writeText }, configurable: true });
  }

  afterEach(() => Reflect.deleteProperty(navigator, 'clipboard'));

  async function render(context?: string) {
    const fixture = TestBed.createComponent(CopyBlock);
    fixture.componentRef.setInput('text', 'some text');
    fixture.componentRef.setInput('context', context);
    await fixture.whenStable();
    const root = fixture.nativeElement as HTMLElement;
    const click = async () => {
      root.querySelector<HTMLButtonElement>('.copy button')!.click();
      await fixture.whenStable();
    };
    return { root, click };
  }

  it('copies the text', async () => {
    const writeText = vi.fn(() => Promise.resolve());
    stubClipboard(writeText);
    const { root, click } = await render();
    expect(root.querySelector('pre')!.textContent).toBe('some text');

    await click();
    expect(writeText).toHaveBeenCalledWith('some text');
    expect(root.querySelector('.copy')!.textContent).toContain('Copied');
  });

  it('keeps the context in the button name after copying, hidden from sight', async () => {
    stubClipboard(() => Promise.resolve());
    const { root, click } = await render('formal');
    const button = root.querySelector('.copy button')!;
    expect(button.querySelector('.visually-hidden')!.textContent?.trim()).toBe(': formal');

    await click();
    expect(button.textContent?.replace(/\s+/g, ' ').trim()).toBe('Copied: formal');
  });

  it('adds nothing to the button without a context', async () => {
    const { root } = await render();
    expect(root.querySelector('.visually-hidden')!.textContent).toBe('');
    expect(root.querySelector('.copy button')!.textContent?.trim()).toBe('Copy');
  });

  it('selects the text for a manual copy when the clipboard is refused', async () => {
    stubClipboard(() => Promise.reject(new Error('denied')));
    const { root, click } = await render();

    await click();
    expect(getSelection()!.toString()).toBe('some text');
    expect(root.querySelector('.copy')!.textContent).toContain('Press ⌘C');
  });
});
