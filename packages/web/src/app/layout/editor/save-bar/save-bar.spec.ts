import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { RESUME_CONTENT_FIXTURE } from '../../resume-content/resume-content.fixture';
import { ResumeDrafts } from '../../resume-draft/resume-draft';
import { ResumeFieldErrors } from '../../resume-saving/resume-field-errors';
import { SaveBar } from './save-bar';

describe('SaveBar', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), ResumeFieldErrors],
    });
  });

  function render() {
    const drafts = TestBed.inject(ResumeDrafts);
    drafts.open('cv', RESUME_CONTENT_FIXTURE, 1);
    const fixture = TestBed.createComponent(SaveBar);
    fixture.componentRef.setInput('slug', 'cv');
    TestBed.tick();
    const root = fixture.nativeElement as HTMLElement;
    const button = (text: string) =>
      [...root.querySelectorAll('button')].find((el) => el.textContent.trim() === text)!;
    const edit = () => {
      drafts.set('cv', { ...drafts.draft('cv')!, title: 'New' });
      TestBed.tick();
    };
    const block = () => {
      fixture.componentRef.setInput('blocked', true);
      TestBed.tick();
    };
    return { drafts, fixture, root, button, edit, block };
  }

  it('enables Save and Discard only for a dirty draft', () => {
    const { button, edit } = render();
    expect(button('Save as @2').disabled).toBe(true);
    expect(button('Discard').disabled).toBe(true);

    edit();
    expect(button('Save as @2').disabled).toBe(false);
    expect(button('Discard').disabled).toBe(false);
  });

  it('disables Save while blocked', () => {
    const { button, edit, block } = render();
    edit();

    block();
    expect(button('Save as @2').disabled).toBe(true);
  });

  it('enables Discard while blocked over a clean draft', () => {
    const { drafts, button, block } = render();
    block();
    expect(button('Discard').disabled).toBe(false);

    const before = drafts.draft('cv');
    button('Discard').click();
    TestBed.tick();
    expect(drafts.draft('cv')).not.toBe(before);
  });
});
