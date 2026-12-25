import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { RESUME_CONTENT_FIXTURE } from '../../resume-content/resume-content.fixture';
import { ResumeDrafts } from '../../resume-draft/resume-draft';
import { UnsavedEdits } from './unsaved-edits';

const SAVE_URL = '/api/v1/resumes/cv/revisions?basedOn=9&seen=9';

describe('UnsavedEdits', () => {
  beforeAll(() => {
    Object.assign(HTMLDialogElement.prototype, {
      showModal(this: HTMLDialogElement) {
        this.open = true;
      },
      close(this: HTMLDialogElement) {
        this.open = false;
      },
    });
  });

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
  });

  async function render(exporting = false) {
    const drafts = TestBed.inject(ResumeDrafts);
    drafts.open('cv', RESUME_CONTENT_FIXTURE, 9);
    drafts.set('cv', { ...drafts.draft('cv')!, title: 'Mine' });
    const fixture = TestBed.createComponent(UnsavedEdits);
    const left: string[] = [];
    fixture.componentInstance.leave.subscribe((slug) => left.push(slug));
    const exported: object[] = [];
    fixture.componentInstance.exportSaved.subscribe((target) => exported.push(target));
    let resolved = 0;
    fixture.componentInstance.resolveConflict.subscribe(() => resolved++);
    const http = TestBed.inject(HttpTestingController);
    TestBed.tick();
    http.expectOne('/api/v1/user').flush(null, { status: 401, statusText: 'Unauthorized' });
    if (exporting) {
      fixture.componentInstance.askToExport('cv');
    } else {
      fixture.componentInstance.askToLeave('cv', 'other');
    }
    await fixture.whenStable();
    const root = fixture.nativeElement as HTMLElement;
    const press = async (action: string) => {
      root.querySelector<HTMLButtonElement>(`.${action} button`)!.click();
      await new Promise((resolve) => setTimeout(resolve));
      TestBed.tick();
    };
    const answer = async (body: object | null, status = 200) => {
      http.expectOne(SAVE_URL).flush(body, { status, statusText: String(status) });
      await new Promise((resolve) => setTimeout(resolve));
      TestBed.tick();
      if (status >= 500) {
        http.expectOne('/api/v1/resumes/cv/content').error(new ProgressEvent('error'));
        await new Promise((resolve) => setTimeout(resolve));
        TestBed.tick();
      }
    };
    const button = (action: string) => root.querySelector<HTMLButtonElement>(`.${action} button`)!;
    const resolutions = () => resolved;
    const dialog = root.querySelector('dialog')!;
    return { root, drafts, left, exported, resolutions, press, answer, button, http, dialog };
  }

  it('discards and leaves', async () => {
    const { root, drafts, left, press, dialog } = await render();
    expect(root.textContent).toContain('Your edits to cv@9 are not saved.');
    await press('discard');
    expect(drafts.dirty('cv')).toBe(false);
    expect(left).toEqual(['other']);
    expect(dialog.open).toBe(false);
  });

  it('stays with the edits', async () => {
    const { drafts, left, press, dialog } = await render();
    await press('stay');
    expect(drafts.dirty('cv')).toBe(true);
    expect(left).toEqual([]);
    expect(dialog.open).toBe(false);
  });

  it('leaves once the save succeeded', async () => {
    const { left, press, http } = await render();
    await press('save');
    expect(left).toEqual([]);
    http.expectOne(SAVE_URL).flush({ revision: 10, saved: true });
    await new Promise((resolve) => setTimeout(resolve));
    expect(left).toEqual(['other']);
  });

  it('stays open and says why when the save failed', async () => {
    const { root, left, press, answer, dialog } = await render();
    await press('save');
    await answer(null, 500);
    expect(root.querySelector('[role="alert"]')!.textContent).toContain('the server did not answer');
    expect(dialog.open).toBe(true);
    expect(left).toEqual([]);
  });

  it('cannot discard while the save is running', async () => {
    const { root, press, http } = await render();
    await press('save');

    expect(root.querySelector<HTMLButtonElement>('.discard button')!.disabled).toBe(true);
    http.expectOne(SAVE_URL).flush({ revision: 10, saved: true });
  });

  it('exports once the save succeeded', async () => {
    const { root, exported, press, answer, dialog } = await render(true);
    expect(root.textContent).toContain('export @9 as it is');
    await press('save');
    expect(exported).toEqual([]);
    await answer({ revision: 10, saved: true });
    expect(exported).toEqual([{ slug: 'cv', revision: 10 }]);
    expect(dialog.open).toBe(false);
  });

  it('exports the saved revision and keeps the draft', async () => {
    const { drafts, exported, press, button, dialog, http } = await render(true);
    expect(button('export-saved').textContent).toContain('Export saved @9');
    await press('export-saved');
    expect(exported).toEqual([{ slug: 'cv', revision: 9 }]);
    expect(drafts.dirty('cv')).toBe(true);
    expect(dialog.open).toBe(false);
    http.expectNone(SAVE_URL);
  });

  it('keeps editing without exporting or opening the editor', async () => {
    const { exported, resolutions, press, dialog } = await render(true);
    await press('stay');
    expect(exported).toEqual([]);
    expect(resolutions()).toBe(0);
    expect(dialog.open).toBe(false);
  });

  it('exports nothing and says why when the save failed', async () => {
    const { root, exported, press, answer, dialog } = await render(true);
    await press('save');
    await answer(null, 500);
    expect(root.querySelector('mr-save-problem')!.textContent).toContain('the server did not answer');
    expect(dialog.open).toBe(true);
    expect(exported).toEqual([]);
  });

  it('exports the revision the server answered with when there was nothing new to write', async () => {
    const { exported, press, answer } = await render(true);
    await press('save');
    await answer({ revision: 9, saved: false });
    expect(exported).toEqual([{ slug: 'cv', revision: 9 }]);
  });

  it('exports nothing when the content is rejected', async () => {
    const { exported, drafts, press, answer, dialog } = await render(true);
    await press('save');
    await answer({ error: 'invalid-content', problems: [] }, 422);
    expect(exported).toEqual([]);
    expect(dialog.open).toBe(true);
    expect(drafts.dirty('cv')).toBe(true);
  });

  it('stops blaming a rejected field once it is changed', async () => {
    const { root, drafts, press, answer } = await render();
    await press('save');
    await answer(
      { error: 'invalid-content', problems: [{ path: 'title', code: 'required', message: 'Title' }] },
      422,
    );
    expect(root.querySelector('mr-save-problem')).not.toBeNull();

    drafts.set('cv', { ...drafts.draft('cv')!, title: 'Fixed' });
    TestBed.tick();
    expect(root.querySelector('mr-save-problem')).toBeNull();
  });

  it('disables every action while saving, and does not export after a dismissal', async () => {
    const { exported, press, answer, button, dialog } = await render(true);
    await press('save');
    expect(['export-saved', 'stay', 'save'].map((action) => button(action).disabled)).toEqual([
      true,
      true,
      true,
    ]);
    dialog.close();
    await answer({ revision: 10, saved: true });
    expect(exported).toEqual([]);
  });

  it('shows a conflict met while saving, and sends Keep editing to the editor', async () => {
    const { root, exported, resolutions, press, answer, button } = await render(true);
    await press('save');
    await answer({ error: 'revision-conflict', revision: 12, author: 'claude' }, 409);
    expect(root.querySelector('[role="alert"]')!.textContent).toContain('@12 was saved');
    expect(button('save').disabled).toBe(true);
    expect(button('export-saved').textContent).toContain('Export saved @12');
    await press('stay');
    expect(resolutions()).toBe(1);
    expect(exported).toEqual([]);
  });
});
