import { TestBed } from '@angular/core/testing';
import { DateRange } from './date-range';

describe('DateRange', () => {
  async function render(from: string, to: string | null) {
    const fixture = TestBed.createComponent(DateRange);
    fixture.componentRef.setInput('from', from);
    fixture.componentRef.setInput('to', to);
    fixture.componentRef.setInput('itemName', 'employer Acme');
    await fixture.whenStable();
    const inputs = (fixture.nativeElement as HTMLElement).querySelectorAll('input');
    const emitted: (string | null)[] = [];
    fixture.componentInstance.from.subscribe((value) => emitted.push(value));
    fixture.componentInstance.to.subscribe((value) => emitted.push(value));
    const type = async (index: number, value: string) => {
      inputs[index]!.value = value;
      inputs[index]!.dispatchEvent(new Event('input'));
      await fixture.whenStable();
    };
    const leave = async (index: number) => {
      inputs[index]!.dispatchEvent(new Event('focusout', { bubbles: true }));
      await fixture.whenStable();
    };
    return { fixture, inputs, emitted, type, leave };
  }

  it('shows stored dates as MM.YYYY without rewriting them', async () => {
    const { inputs, emitted } = await render('September 2014', null);

    expect(inputs[0]!.value).toBe('09.2014');
    expect(inputs[1]!.value).toBe('');
    expect(inputs[1]!.placeholder).toBe('present');
    expect(emitted).toEqual([]);
  });

  it('names the pair of fields after its item', async () => {
    const { fixture } = await render('', null);
    const group = (fixture.nativeElement as HTMLElement).querySelector('[role="group"]')!;
    expect(group.getAttribute('aria-label')).toBe('Dates of employer Acme');
  });

  it('stores a finished MM.YYYY in English and keeps the typed text', async () => {
    const { fixture, inputs, type } = await render('', null);

    await type(0, '03.201');
    expect(fixture.componentInstance.from()).toBe('03.201');
    await type(0, '03.2019');

    expect(fixture.componentInstance.from()).toBe('March 2019');
    expect(inputs[0]!.value).toBe('03.2019');
  });

  it('leaves a month name alone while it is typed, then shows it as MM.YYYY', async () => {
    const { inputs, type, leave } = await render('', null);

    await type(0, 'March 2019');
    expect(inputs[0]!.value).toBe('March 2019');
    await leave(0);
    expect(inputs[0]!.value).toBe('03.2019');
  });

  it('stores an emptied "to" date as present', async () => {
    const { fixture, type } = await render('March 2019', 'April 2021');

    await type(1, '');

    expect(fixture.componentInstance.to()).toBeNull();
  });

  it('shows a value that changed from outside', async () => {
    const { fixture, inputs, type } = await render('March 2019', null);
    await type(0, '04.2019');

    fixture.componentRef.setInput('from', 'May 2020');
    await fixture.whenStable();

    expect(inputs[0]!.value).toBe('05.2020');
  });
});
