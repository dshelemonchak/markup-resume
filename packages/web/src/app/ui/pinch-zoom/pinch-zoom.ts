import { DestroyRef, Directive, ElementRef, inject, input, model, output } from '@angular/core';
import { type ZoomSetting, clamp, scaleZoom } from '../zoom';

/** Safari's non-standard pinch event; scale is relative to the start of the gesture. */
interface GestureEvent extends UIEvent {
  readonly scale: number;
  readonly clientX: number;
  readonly clientY: number;
}

/** A point in the app window's coordinates, as clientX and clientY. */
export interface ZoomFocus {
  readonly x: number;
  readonly y: number;
}

/** Wheel delta to zoom factor: a trackpad pinch sends small deltas, a mouse notch is capped. */
const WHEEL_SENSITIVITY = 0.01;
const MAX_WHEEL_DELTA = 25;

/**
 * Turns a trackpad pinch over the host into zoom, instead of the browser zooming the whole page.
 * Chrome, Edge and Firefox report a pinch as a wheel event with ctrlKey set (so does ctrl + mouse
 * wheel); Safari sends gesture events instead. Plain scrolling is left alone.
 *
 * An iframe gets its own events, so the directive also listens on the document of each
 * same-origin iframe inside the host as it loads.
 *
 * Each change of zoom first reports where the pinch is (zoomFocus), so the content can keep that point in place.
 */
@Directive({ selector: '[mrPinchZoom]' })
export class PinchZoom {
  readonly zoom = model<ZoomSetting>('fit');
  /** Scale the content is shown at; the starting point while zoom is 'fit'. */
  readonly scale = input.required<number>();
  /** Where the pinch is, in the app window, just before the zoom it makes. */
  readonly zoomFocus = output<ZoomFocus>();

  private gestureStartScale = 1;

  constructor() {
    const host = inject<ElementRef<HTMLElement>>(ElementRef).nativeElement;
    const controller = new AbortController();
    inject(DestroyRef).onDestroy(() => controller.abort());
    const options = { passive: false, signal: controller.signal };

    const listen = (target: EventTarget) => {
      target.addEventListener('wheel', (event) => this.onWheel(event as WheelEvent), options);
      target.addEventListener('gesturestart', (event) => this.onGestureStart(event as GestureEvent), options);
      target.addEventListener(
        'gesturechange',
        (event) => this.onGestureChange(event as GestureEvent),
        options,
      );
    };

    listen(host);
    // load does not bubble, but it can be caught on the way down to the iframe.
    host.addEventListener(
      'load',
      (event) => {
        const document = event.target instanceof HTMLIFrameElement ? event.target.contentDocument : null;
        if (document) listen(document);
      },
      { capture: true, signal: controller.signal },
    );
  }

  private current(): number {
    const zoom = this.zoom();
    return zoom === 'fit' ? this.scale() : zoom;
  }

  private onWheel(event: WheelEvent): void {
    if (!event.ctrlKey) return;
    event.preventDefault();
    const delta = clamp(event.deltaY, -MAX_WHEEL_DELTA, MAX_WHEEL_DELTA);
    this.zoomAt(event, scaleZoom(this.current(), Math.exp(-delta * WHEEL_SENSITIVITY)));
  }

  private onGestureStart(event: GestureEvent): void {
    event.preventDefault();
    this.gestureStartScale = this.current();
  }

  private onGestureChange(event: GestureEvent): void {
    event.preventDefault();
    this.zoomAt(event, scaleZoom(this.gestureStartScale, event.scale));
  }

  /** Zooms to `next`, reporting the pinch's point first; at a zoom limit nothing changes, so nothing is reported. */
  private zoomAt(event: WheelEvent | GestureEvent, next: number): void {
    if (next === this.current()) {
      return;
    }
    this.zoomFocus.emit(focusInAppWindow(event));
    this.zoom.set(next);
  }
}

/**
 * The event's point in the app window. An event from inside an iframe has the iframe's coordinates: they are
 * moved by the iframe's place and scaled by its CSS transform.
 */
export function focusInAppWindow(event: WheelEvent | GestureEvent): ZoomFocus {
  const frame = event.view?.frameElement;
  if (!(frame instanceof HTMLElement) || frame.offsetWidth === 0) {
    return { x: event.clientX, y: event.clientY };
  }
  const box = frame.getBoundingClientRect();
  const scale = box.width / frame.offsetWidth;
  return { x: box.left + event.clientX * scale, y: box.top + event.clientY * scale };
}
