import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  type ElementRef,
  afterNextRender,
  afterRenderEffect,
  computed,
  effect,
  inject,
  input,
  model,
  output,
  signal,
  viewChild,
} from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import { DomSanitizer } from '@angular/platform-browser';
import type { ZoomFocus } from '../../ui/pinch-zoom/pinch-zoom';
import { type ZoomSetting, fitScale } from '../../ui/zoom';
import type { PreviewMode } from '../preview-mode';
import { type DocumentInfo, pageCount, primaryFontFamily } from '../document-info';

/** A4 at 96 dpi: 210 × 297 mm. */
const PAGE = { width: 794, height: 1123 } as const;

/**
 * Pages a CV may take: the templates are one A4 page, and their rules tell Claude so. The designed version is
 * measured as it prints: its screen padding is the @page margin, so a document taller than the A4 sheet runs onto a
 * second page. The ATS version is one column and runs longer by design, so it is not held to this.
 */
const MAX_PAGES = 1;

/** Zoom steps closer than this in time and space are one pinch, which keeps the point it began at. */
const PINCH_PAUSE_MS = 400;
const PINCH_MOVE_PX = 4;

/**
 * Preview of one CV document. The CV is a standalone HTML file rendered in a sandboxed iframe,
 * so the app's styles and the CV's styles never mix and the preview matches the PDF render:
 * no scripts run inside (no allow-scripts), but same origin lets the app measure the document
 * and switch its data-resume-mode (visual / ATS).
 *
 * The zoom setting is owned outside (the controls live in the status bar); the canvas turns it
 * into a scale, since only the canvas knows the space available for "fit".
 */
@Component({
  selector: 'mr-document-canvas',
  imports: [TranslocoPipe],
  templateUrl: './document-canvas.html',
  styleUrl: './document-canvas.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DocumentCanvas {
  /** URL of the CV document. App-provided, never user input. */
  readonly src = input.required<string>();
  readonly html = input<string | null>(null);
  readonly stale = input(false);
  readonly mode = input<PreviewMode>('visual');
  readonly zoom = model<ZoomSetting>('fit');
  /** Emitted whenever the measured pages, font or the applied scale change. */
  readonly documentInfo = output<DocumentInfo>();

  private readonly sanitizer = inject(DomSanitizer);
  private readonly viewport = viewChild.required<ElementRef<HTMLElement>>('viewport');
  private readonly sheet = viewChild.required<ElementRef<HTMLElement>>('sheet');
  private readonly frame = viewChild.required<ElementRef<HTMLIFrameElement>>('frame');

  protected readonly pageWidth = PAGE.width;
  protected readonly safeSrc = computed(() => this.sanitizer.bypassSecurityTrustResourceUrl(this.src()));
  protected readonly safeHtml = computed(() => {
    const html = this.html();
    return html === null ? null : this.sanitizer.bypassSecurityTrustHtml(html);
  });

  private readonly available = signal({ width: 0, height: 0 });
  private readonly loadedFrame = signal<HTMLIFrameElement | null>(null);
  protected readonly contentHeight = signal<number>(PAGE.height);
  private readonly font = signal<string | null>(null);
  private stopWatchingSize: (() => void) | undefined;
  /** A point of the document (in its own px) kept at a point of the app window while a pinch goes on. */
  private held: { readonly document: ZoomFocus; readonly window: ZoomFocus; readonly at: number } | null =
    null;

  protected readonly scale = computed(() => {
    const zoom = this.zoom();
    return zoom === 'fit' ? fitScale(this.available(), PAGE) : zoom;
  });
  private readonly info = computed<DocumentInfo>(() => ({
    pages: pageCount(this.contentHeight(), PAGE.height),
    font: this.font(),
    scale: this.scale(),
  }));
  protected readonly overflowing = computed(() => this.mode() === 'visual' && this.info().pages > MAX_PAGES);

  constructor() {
    const destroyRef = inject(DestroyRef);
    afterNextRender(() => {
      // contentRect excludes the viewport's padding, so it is the space the sheet may use.
      const observer = new ResizeObserver(([entry]) => {
        if (!entry) return;
        const { width, height } = entry.contentRect;
        this.available.set({ width, height });
      });
      observer.observe(this.viewport().nativeElement);
      destroyRef.onDestroy(() => observer.disconnect());
    });

    effect(() => {
      const mode = this.mode();
      const loaded = this.loadedFrame();
      if (loaded && loaded === this.frame().nativeElement) {
        this.applyMode(mode);
      }
    });

    effect(() => this.documentInfo.emit(this.info()));

    // Once the sheet has its new size, scroll so the held point is back where it was.
    afterRenderEffect(() => {
      const scale = this.scale();
      const held = this.held;
      if (!held || performance.now() - held.at > PINCH_PAUSE_MS) {
        return;
      }
      const sheet = this.sheet().nativeElement.getBoundingClientRect();
      const viewport = this.viewport().nativeElement;
      viewport.scrollLeft += sheet.left + held.document.x * scale - held.window.x;
      viewport.scrollTop += sheet.top + held.document.y * scale - held.window.y;
    });
    destroyRef.onDestroy(() => this.stopWatchingSize?.());
  }

  /**
   * Keeps the document point now under `point` (in the app window) there as the scale changes: a pinch zooms into
   * the place it is made at, and the sheet's other parts move out of view. A sheet narrower than the canvas stays
   * centred and cannot be scrolled sideways, so the point may drift; a pinch keeps the point it began at, and the
   * scroll brings it back once the sheet is wide enough.
   */
  holdPoint(point: ZoomFocus): void {
    const now = performance.now();
    const held = this.held;
    const samePinch =
      held !== null &&
      now - held.at <= PINCH_PAUSE_MS &&
      Math.hypot(point.x - held.window.x, point.y - held.window.y) <= PINCH_MOVE_PX;
    if (samePinch) {
      this.held = { ...held, window: point, at: now };
      return;
    }
    const sheet = this.sheet().nativeElement.getBoundingClientRect();
    const scale = sheet.width / PAGE.width;
    if (!scale) {
      return;
    }
    this.held = {
      document: { x: (point.x - sheet.left) / scale, y: (point.y - sheet.top) / scale },
      window: point,
      at: now,
    };
  }

  protected onLoad(): void {
    const frame = this.frame().nativeElement;
    if (frame.contentWindow?.location.href === 'about:blank') {
      return;
    }
    this.loadedFrame.set(frame);
    this.applyMode(this.mode());
    this.watchSize();
  }

  /** Switches the document's mode, then measures it. */
  private applyMode(mode: PreviewMode): void {
    const document = this.frame().nativeElement.contentDocument;
    if (!document?.documentElement) return;
    document.documentElement.setAttribute('data-resume-mode', mode);
    this.measure(document);
  }

  /**
   * Height for the frame, and the font. The frame must be at least as tall as the document, or the document
   * scrolls inside it: a vertical scrollbar, which then takes width and adds a horizontal one. scrollHeight
   * rounds a fractional height down, so the layout height is rounded up instead.
   *
   * scrollHeight is never below the frame's own height, so a frame left tall by the previous CV would report that
   * height again and never shrink. The frame is set to the page height for the measure, and to the result after it.
   */
  private measure(document: Document): void {
    const frame = this.frame().nativeElement;
    frame.style.height = `${PAGE.height}px`;
    const root = document.documentElement;
    const height = Math.max(root.scrollHeight, Math.ceil(root.getBoundingClientRect().height));
    const contentHeight = Math.max(PAGE.height, height);
    frame.style.height = `${contentHeight}px`;
    this.contentHeight.set(contentHeight);
    const view = document.defaultView;
    this.font.set(
      view && document.body ? primaryFontFamily(view.getComputedStyle(document.body).fontFamily) : null,
    );
  }

  /** Measures again whenever the document's size changes after load, e.g. when its web fonts arrive. */
  private watchSize(): void {
    this.stopWatchingSize?.();
    const document = this.frame().nativeElement.contentDocument;
    const view = document?.defaultView;
    if (!document || !view || !('ResizeObserver' in view)) return;
    // The observer of the frame's own window: the document lives there.
    const observer = new view.ResizeObserver(() => this.measure(document));
    observer.observe(document.documentElement);
    this.stopWatchingSize = () => observer.disconnect();
  }
}
