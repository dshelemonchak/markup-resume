import { TestBed } from '@angular/core/testing';
import { toContent, toDraft } from '../../resume-draft/resume-draft-content';
import { RESUME_CONTENT_FIXTURE } from '../../resume-content/resume-content.fixture';
import { ContactsEditor } from './contacts-editor';

describe('ContactsEditor', () => {
  async function render() {
    const draft = toDraft(RESUME_CONTENT_FIXTURE);
    const fixture = TestBed.createComponent(ContactsEditor);
    fixture.componentRef.setInput('contacts', draft.person.contacts);
    await fixture.whenStable();
    const root = fixture.nativeElement as HTMLElement;
    document.body.append(root);
    const saved = () =>
      toContent({ ...draft, person: { ...draft.person, contacts: fixture.componentInstance.contacts() } })
        .person.contacts;
    const click = async (element: Element) => {
      (element as HTMLElement).click();
      await fixture.whenStable();
    };
    const button = (text: string) =>
      [...root.querySelectorAll('button')].find((el) => el.textContent.trim() === text)!;
    const labelled = (label: string) => root.querySelector(`[aria-label="${label}"]`)!;
    return { fixture, root, saved, click, button, labelled };
  }

  afterEach(() => {
    document.body.innerHTML = '';
  });

  it('offers lower-case kinds, and a location has no link', async () => {
    const { fixture, root, saved } = await render();
    const select = root.querySelector('select')!;
    expect([...select.options].map((option) => option.textContent.trim())).toEqual([
      'email',
      'phone',
      'linkedin',
      'github',
      'telegram',
      'website',
      'location',
    ]);
    expect(select.value).toBe('EMAIL');

    select.value = 'LOCATION';
    select.dispatchEvent(new Event('change'));
    await fixture.whenStable();

    expect(saved()[0]).toEqual({ kind: 'LOCATION', label: 'alex.morgan@example.com', href: null });
    expect(root.querySelector('[data-key]')!.querySelector('.link')).toBeNull();

    select.value = 'EMAIL';
    select.dispatchEvent(new Event('change'));
    await fixture.whenStable();
    expect(saved()[0]!.href).toBe('mailto:alex.morgan@example.com');
  });

  it('adds a contact and focuses its label', async () => {
    const { root, click, button, saved } = await render();

    await click(button('Add contact'));

    expect(saved().at(-1)).toEqual({ kind: 'EMAIL', label: '', href: null });
    expect(document.activeElement).toBe([...root.querySelectorAll('.title-field input')].at(-1));
  });

  it('removes, undoes and moves a contact', async () => {
    const { root, click, button, labelled, saved } = await render();
    const kinds = () => saved().map((contact) => contact.kind);

    await click(labelled('Remove contact alex.morgan@example.com'));
    expect(kinds()).toEqual(['LINKEDIN', 'GITHUB', 'PHONE']);
    expect(root.textContent).toContain('Contact removed');
    await click(button('Undo'));
    await click(labelled('More actions for contact alex.morgan@example.com'));
    await click(button('Move down'));

    expect(kinds()).toEqual(['LINKEDIN', 'EMAIL', 'GITHUB', 'PHONE']);
  });
});
