import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import { ResumeApi } from '../../api/resume-api';
import { UserSettingsApi } from '../../api/user-settings-api';
import { Button } from '../../ui/button/button';
import { SelectField, type SelectOption } from '../../ui/form/select-field/select-field';

@Component({
  selector: 'mr-account',
  imports: [Button, SelectField, TranslocoPipe],
  templateUrl: './account.html',
  styleUrl: './account.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Account {
  private readonly userSettingsApi = inject(UserSettingsApi);
  protected readonly settings = this.userSettingsApi.settings();
  protected readonly templates = inject(ResumeApi).templates();

  protected readonly options = computed<readonly SelectOption[]>(() =>
    this.templates.hasValue() ? this.templates.value().map(({ name }) => ({ value: name, label: name })) : [],
  );
  private readonly pending = signal<string | null>(null);
  protected readonly shown = computed(
    () => this.pending() ?? (this.settings.hasValue() ? this.settings.value().defaultTemplate : ''),
  );
  protected readonly outcome = signal<'saved' | 'failed' | null>(null);
  protected readonly loadFailed = computed(() =>
    [this.settings, this.templates].some((resource) => resource.error() && !resource.isLoading()),
  );
  private choices = 0;

  protected async choose(defaultTemplate: string): Promise<void> {
    const choice = ++this.choices;
    this.pending.set(defaultTemplate);
    this.outcome.set(null);
    let outcome: 'saved' | 'failed' = 'saved';
    try {
      this.settings.set(await this.userSettingsApi.save({ defaultTemplate }));
    } catch {
      outcome = 'failed';
    }
    if (choice === this.choices) {
      this.pending.set(null);
      this.outcome.set(outcome);
    }
  }

  protected retry(): void {
    for (const resource of [this.settings, this.templates]) {
      if (resource.error()) {
        resource.reload();
      }
    }
  }
}
