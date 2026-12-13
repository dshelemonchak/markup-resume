import { TestBed } from '@angular/core/testing';
import { SearchField } from './search-field';

describe('SearchField', () => {
  it('labels the field and reports what is typed', async () => {
    const fixture = TestBed.createComponent(SearchField);
    fixture.componentRef.setInput('label', 'Search applications');
    await fixture.whenStable();
    const root = fixture.nativeElement as HTMLElement;
    const field = root.querySelector('input')!;

    expect(root.querySelector(`label[for="${field.id}"]`)?.textContent).toBe('Search applications');
    expect(field.placeholder).toBe('Search applications');

    field.value = 'angular';
    field.dispatchEvent(new Event('input'));
    expect(fixture.componentInstance.value()).toBe('angular');
  });
});
