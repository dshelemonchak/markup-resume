import { TestBed } from '@angular/core/testing';
import { DocumentCanvas } from './document-canvas';
import type { DocumentInfo } from '../document-info';

describe('DocumentCanvas', () => {
  beforeEach(() => {
    // jsdom has no ResizeObserver; the canvas then keeps its "not measured yet" 100% fit.
    vi.stubGlobal(
      'ResizeObserver',
      class {
        observe(): void {}
        disconnect(): void {}
      },
    );
  });

  afterEach(() => vi.unstubAllGlobals());

  async function render() {
    const fixture = TestBed.createComponent(DocumentCanvas);
    fixture.componentRef.setInput('src', '/api/v1/resumes/sample/document');
    await fixture.whenStable();
    return { fixture, root: fixture.nativeElement as HTMLElement };
  }

  it('renders the CV in a sandboxed iframe without scripts', async () => {
    const { root } = await render();
    const frame = root.querySelector('iframe')!;
    expect(frame.getAttribute('title')).toBe('CV preview');
    expect(frame.getAttribute('sandbox')).toBe('allow-same-origin');
    expect(frame.getAttribute('src')).toBe('/api/v1/resumes/sample/document');
  });

  it('shows the draft as srcdoc with the same sandbox, and the document again once it is gone', async () => {
    const { fixture, root } = await render();
    const frame = () => root.querySelector('iframe')!;
    expect(frame().hasAttribute('srcdoc')).toBe(false);

    fixture.componentRef.setInput('html', '<!doctype html><style>p{color:red}</style><p>Draft</p>');
    await fixture.whenStable();
    expect(frame().getAttribute('srcdoc')).toBe('<!doctype html><style>p{color:red}</style><p>Draft</p>');
    expect(frame().getAttribute('sandbox')).toBe('allow-same-origin');
    expect(frame().hasAttribute('src')).toBe(false);

    fixture.componentRef.setInput('html', null);
    await fixture.whenStable();
    expect(frame().hasAttribute('srcdoc')).toBe(false);
    expect(frame().getAttribute('src')).toBe('/api/v1/resumes/sample/document');
  });

  it('starts a new frame for the draft, so that Back leaves the page, and keeps it while the draft changes', async () => {
    const { fixture, root } = await render();
    const saved = root.querySelector('iframe');
    fixture.componentRef.setInput('html', '<p>One</p>');
    await fixture.whenStable();
    const draft = root.querySelector('iframe');
    expect(draft).not.toBe(saved);

    fixture.componentRef.setInput('html', '<p>Two</p>');
    await fixture.whenStable();
    expect(root.querySelector('iframe')).toBe(draft);
  });

  it('says so while the preview is out of date', async () => {
    const { fixture, root } = await render();
    const notice = root.querySelector('.notice[role="status"]');
    expect(notice?.textContent?.trim()).toBe('');
    fixture.componentRef.setInput('stale', true);
    await fixture.whenStable();
    expect(notice?.textContent).toContain('may be out of date');
  });

  it('applies the zoom setting as the scale and reports it', async () => {
    const { fixture, root } = await render();
    const reported: DocumentInfo[] = [];
    fixture.componentInstance.documentInfo.subscribe((info) => reported.push(info));

    fixture.componentRef.setInput('zoom', 1.5);
    await fixture.whenStable();
    expect(root.querySelector<HTMLElement>('.sheet')!.style.width).toBe(`${794 * 1.5}px`);
    expect(reported.at(-1)).toEqual({ pages: 1, font: null, scale: 1.5 });
  });

  it('keeps the pinched point of the sheet in place as the zoom changes', async () => {
    const { fixture, root } = await render();
    const viewport = root.querySelector<HTMLElement>('.viewport')!;
    const sheet = root.querySelector<HTMLElement>('.sheet')!;
    // jsdom has no layout: the sheet starts at (100, 50) in the app window and moves as the canvas scrolls.
    let scroll = { left: 0, top: 0 };
    Object.defineProperties(viewport, {
      scrollLeft: { get: () => scroll.left, set: (left: number) => (scroll = { ...scroll, left }) },
      scrollTop: { get: () => scroll.top, set: (top: number) => (scroll = { ...scroll, top }) },
    });
    sheet.getBoundingClientRect = () =>
      ({
        left: 100 - scroll.left,
        top: 50 - scroll.top,
        width: Number.parseFloat(sheet.style.width),
      }) as DOMRect;

    // At 100% the point (400, 250) of the window is the document's (300, 200).
    fixture.componentInstance.holdPoint({ x: 400, y: 250 });
    fixture.componentRef.setInput('zoom', 2);
    await fixture.whenStable();

    // At 200% that point of the document is 600, 400 px into the sheet: scrolled to stay at (400, 250).
    expect(scroll).toEqual({ left: 300, top: 200 });
  });

  it('makes the frame as tall as the document, rounding a fractional height up so it never scrolls inside', async () => {
    const { fixture, root } = await render();
    const frame = root.querySelector('iframe')!;
    // jsdom loads no frame content: give the frame a document.
    const document = window.document.implementation.createHTMLDocument('CV');
    Object.defineProperty(frame, 'contentDocument', { value: document });
    const page = document.documentElement;
    // A layout height of 1124.59 px, which scrollHeight reports as 1124.
    Object.defineProperty(page, 'scrollHeight', { value: 1124, configurable: true });
    page.getBoundingClientRect = () => ({ height: 1124.59 }) as DOMRect;
    frame.dispatchEvent(new Event('load'));
    await fixture.whenStable();
    expect(frame.style.height).toBe('1125px');
  });

  it('goes back to the A4 height when a shorter CV replaces a taller one', async () => {
    const { fixture, root } = await render();
    const frame = root.querySelector('iframe')!;
    /** Loads a document whose content is `content` px tall; scrollHeight is never below the frame's own height. */
    async function load(content: number) {
      const document = window.document.implementation.createHTMLDocument('CV');
      Object.defineProperty(frame, 'contentDocument', { value: document, configurable: true });
      Object.defineProperty(document.documentElement, 'scrollHeight', {
        get: () => Math.max(content, Number.parseInt(frame.style.height, 10) || 0),
        configurable: true,
      });
      document.documentElement.getBoundingClientRect = () => ({ height: content }) as DOMRect;
      frame.dispatchEvent(new Event('load'));
      await fixture.whenStable();
    }
    await load(1800);
    expect(frame.style.height).toBe('1800px');
    await load(900);
    expect(frame.style.height).toBe('1123px');
    expect(root.querySelector('.overflow')).toBeNull();
  });

  it('keeps the height while the frame of the draft is still loading, also when the mode changes', async () => {
    const { fixture, root } = await render();
    root.addEventListener('load', (event) => event.isTrusted && event.stopImmediatePropagation(), true);
    const saved = root.querySelector('iframe')!;
    const document = window.document.implementation.createHTMLDocument('CV');
    Object.defineProperty(saved, 'contentDocument', { value: document });
    document.documentElement.getBoundingClientRect = () => ({ height: 1800 }) as DOMRect;
    saved.dispatchEvent(new Event('load'));
    await fixture.whenStable();

    fixture.componentRef.setInput('html', '<p>Draft</p>');
    await fixture.whenStable();
    const draft = root.querySelector('iframe')!;
    const blank = window.document.implementation.createHTMLDocument('');
    Object.defineProperty(draft, 'contentDocument', { value: blank });
    fixture.componentRef.setInput('mode', 'ats');
    await fixture.whenStable();
    expect(draft.style.height).toBe('1800px');

    const location = { href: 'about:blank' };
    Object.defineProperty(draft, 'contentWindow', { value: { location } });
    draft.dispatchEvent(new Event('load'));
    await fixture.whenStable();
    expect(draft.style.height).toBe('1800px');

    location.href = 'about:srcdoc';
    draft.dispatchEvent(new Event('load'));
    await fixture.whenStable();
    expect(draft.style.height).toBe('1123px');
    expect(blank.documentElement.getAttribute('data-resume-mode')).toBe('ats');
  });

  describe('overflow shadow', () => {
    /** Loads a frame document of the given height. */
    async function load(fixture: Awaited<ReturnType<typeof render>>['fixture'], height: number) {
      const frame = (fixture.nativeElement as HTMLElement).querySelector('iframe')!;
      const document = window.document.implementation.createHTMLDocument('CV');
      Object.defineProperty(frame, 'contentDocument', { value: document, configurable: true });
      Object.defineProperty(document.documentElement, 'scrollHeight', { value: height, configurable: true });
      document.documentElement.getBoundingClientRect = () => ({ height }) as DOMRect;
      frame.dispatchEvent(new Event('load'));
      await fixture.whenStable();
    }
    const shadow = (root: HTMLElement) => root.querySelector('.overflow');

    it('shows when the CV is taller than one page', async () => {
      const { fixture, root } = await render();
      await load(fixture, 1300);
      expect(shadow(root)).not.toBeNull();
      expect(shadow(root)!.textContent).toContain('The CV is longer than one page');
    });

    it('stays away when the CV fits the page, to the sub-pixel rounding of the measure', async () => {
      const { fixture, root } = await render();
      await load(fixture, 1123);
      expect(shadow(root)).toBeNull();
      await load(fixture, 1124.59);
      expect(shadow(root)).toBeNull();
    });

    it('stays away in the ATS version, which is one column and may run longer', async () => {
      const { fixture, root } = await render();
      fixture.componentRef.setInput('mode', 'ats');
      await load(fixture, 1300);
      expect(shadow(root)).toBeNull();
    });
  });
});
