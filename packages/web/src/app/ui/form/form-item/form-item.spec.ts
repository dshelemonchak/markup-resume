import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { FormItem } from './form-item';

@Component({
  imports: [FormItem],
  template: `<mr-form-item
    titleLabel="Group heading"
    name="group Frontend"
    [titleBelow]="titleBelow()"
    [(title)]="title"
  >
    <span mrItemLead class="lead">Lead</span>
    <p>Body</p>
  </mr-form-item>`,
})
class Host {
  readonly title = signal('Frontend');
  readonly titleBelow = signal(false);
}

describe('FormItem', () => {
  it('edits its title, projects its body and keeps the drag handle inert', async () => {
    const fixture = TestBed.createComponent(Host);
    await fixture.whenStable();
    const root = fixture.nativeElement as HTMLElement;
    const input = root.querySelector('input')!;

    expect(root.querySelector('.head')!.firstElementChild!.className).toBe('lead');
    input.value = 'Web';
    input.dispatchEvent(new Event('input'));

    expect(fixture.componentInstance.title()).toBe('Web');
    expect(root.querySelector('p')!.textContent).toBe('Body');
    expect(root.querySelector<HTMLButtonElement>('[aria-label="Reorder group Frontend"]')!.disabled).toBe(
      true,
    );
  });

  it('puts the title under the row of the lead and the actions on request', async () => {
    const fixture = TestBed.createComponent(Host);
    fixture.componentInstance.titleBelow.set(true);
    await fixture.whenStable();
    const root = fixture.nativeElement as HTMLElement;

    expect(root.querySelector('.head input')).toBeNull();
    expect(root.querySelector<HTMLInputElement>('.body input')!.value).toBe('Frontend');
  });
});
