import { ChangeDetectionStrategy, Component, computed, model, inject } from '@angular/core';
import { TranslocoPipe, translateSignal } from '@jsverse/transloco';
import { Button } from '../../../ui/button/button';
import { FormItem } from '../../../ui/form/form-item/form-item';
import { RemovedRow } from '../../../ui/form/removed-row/removed-row';
import { SelectField } from '../../../ui/form/select-field/select-field';
import { TextField } from '../../../ui/form/text-field/text-field';
import { injectItemList } from '../../../ui/form/item-list';
import { ResumeFieldErrors } from '../../resume-saving/resume-field-errors';
import type { Contact, ContactKind } from '../../resume-content/resume-content';
import type { Drafted } from '../../resume-draft/resume-draft-content';
import type { DraftList } from '../../../ui/form/draft-list';

const KINDS: readonly ContactKind[] = [
  'EMAIL',
  'PHONE',
  'LINKEDIN',
  'GITHUB',
  'TELEGRAM',
  'WEBSITE',
  'LOCATION',
];

/** t(contactsEditor.kind.EMAIL, contactsEditor.kind.PHONE, contactsEditor.kind.LINKEDIN, contactsEditor.kind.GITHUB) */
/** t(contactsEditor.kind.TELEGRAM, contactsEditor.kind.WEBSITE, contactsEditor.kind.LOCATION) */
@Component({
  selector: 'mr-contacts-editor',
  imports: [Button, FormItem, RemovedRow, SelectField, TextField, TranslocoPipe],
  templateUrl: './contacts-editor.html',
  styleUrl: './contacts-editor.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ContactsEditor {
  readonly contacts = model.required<DraftList<Drafted<Contact>>>();

  protected readonly list = injectItemList(this.contacts);
  protected readonly errors = inject(ResumeFieldErrors);

  private readonly kindLabels = translateSignal(KINDS.map((kind) => `contactsEditor.kind.${kind}`));
  protected readonly kindOptions = computed(() =>
    KINDS.map((value, index) => ({ value, label: this.kindLabels()[index]! })),
  );

  protected changeKind(key: string, value: string): void {
    this.list.change(key, { kind: value as ContactKind });
  }
}
