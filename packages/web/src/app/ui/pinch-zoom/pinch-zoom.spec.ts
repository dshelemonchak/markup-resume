import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { PinchZoom, type ZoomFocus, focusInAppWindow } from './pinch-zoom';
import type { ZoomSetting } from '../zoom';

@Component({
  imports: [PinchZoom],
  template: `<div mrPinchZoom [(zoom)]="zoom" [scale]="0.5" (zoomFocus)="focus.push($event)"></div>`,
})
class Host {
  readonly zoom = signal<ZoomSetting>('fit');
  readonly focus: ZoomFocus[] = [];
}

describe('PinchZoom', () => {
  async function render() {
    const fixture = TestBed.createComponent(Host);
    await fixture.whenStable();
    const target = (fixture.nativeElement as HTMLElement).querySelector('div')!;
    return { fixture, zoom: fixture.componentInstance.zoom, focus: fixture.componentInstance.focus, target };
  }

  function gesture(type: string, scale: number): Event {
    return Object.assign(new Event(type, { cancelable: true }), { scale });
  }

  it('zooms on a pinch reported as ctrl + wheel, from the fit scale', async () => {
    const { zoom, target } = await render();
    const pinch = new WheelEvent('wheel', { ctrlKey: true, deltaY: -10, cancelable: true });
    target.dispatchEvent(pinch);
    expect(pinch.defaultPrevented).toBe(true);
    expect(zoom()).toBeCloseTo(0.5 * Math.exp(0.1));
  });

  it('leaves plain scrolling alone', async () => {
    const { zoom, target } = await render();
    const scroll = new WheelEvent('wheel', { deltaY: -10, cancelable: true });
    target.dispatchEvent(scroll);
    expect(scroll.defaultPrevented).toBe(false);
    expect(zoom()).toBe('fit');
  });

  it("zooms on Safari's gesture events relative to the gesture start", async () => {
    const { zoom, target } = await render();
    target.dispatchEvent(gesture('gesturestart', 1));
    target.dispatchEvent(gesture('gesturechange', 1.5));
    expect(zoom()).toBeCloseTo(0.75);
    target.dispatchEvent(gesture('gesturechange', 2));
    expect(zoom()).toBeCloseTo(1);
  });

  it('reports where the pinch is before each zoom it makes, and nothing at the zoom limit', async () => {
    const { fixture, zoom, focus, target } = await render();
    const pinch = () =>
      new WheelEvent('wheel', { ctrlKey: true, deltaY: -25, clientX: 300, clientY: 120, cancelable: true });
    target.dispatchEvent(pinch());
    expect(focus).toEqual([{ x: 300, y: 120 }]);

    zoom.set(2);
    await fixture.whenStable();
    target.dispatchEvent(pinch());
    expect(focus).toHaveLength(1);
  });

  it('moves a point inside the scaled iframe into the app window', () => {
    // The iframe shows the page at half size, from (100, 50) in the app window. (jsdom cannot listen inside an
    // iframe with the app's AbortSignal, so the event is given as the iframe's window would send it.)
    const frame = document.createElement('iframe');
    Object.defineProperty(frame, 'offsetWidth', { value: 794 });
    frame.getBoundingClientRect = () => ({ left: 100, top: 50, width: 397 }) as DOMRect;
    const event = { clientX: 200, clientY: 100, view: { frameElement: frame } } as unknown as WheelEvent;
    expect(focusInAppWindow(event)).toEqual({ x: 200, y: 100 });
  });
});
