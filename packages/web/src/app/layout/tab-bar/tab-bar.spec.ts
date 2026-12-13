import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { TabBar } from './tab-bar';

@Component({ template: '' })
class Blank {}

describe('TabBar', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideRouter([{ path: 'applications', component: Blank }])],
    });
  });

  async function render() {
    const fixture = TestBed.createComponent(TabBar);
    await fixture.whenStable();
    return { fixture, root: fixture.nativeElement as HTMLElement };
  }

  it('links to every main page with an icon and a label', async () => {
    const { root } = await render();
    expect(root.querySelector('nav')?.getAttribute('aria-label')).toBe('Main');
    const tabs = [...root.querySelectorAll<HTMLAnchorElement>('a.tab')];
    expect(tabs.map((tab) => [tab.textContent?.trim(), tab.getAttribute('href')])).toEqual([
      ['Applications', '/applications'],
      ['CVs', '/cvs'],
      ['Master file', '/master-file'],
      ['Templates', '/templates'],
    ]);
    expect(tabs[0]?.querySelector('i')?.className).toBe('bi bi-briefcase');
  });

  it('marks the current page', async () => {
    const { fixture, root } = await render();
    await TestBed.inject(Router).navigateByUrl('/applications');
    await fixture.whenStable();
    const current = root.querySelectorAll('[aria-current="page"]');
    expect([...current].map((tab) => tab.textContent?.trim())).toEqual(['Applications']);
  });
});
