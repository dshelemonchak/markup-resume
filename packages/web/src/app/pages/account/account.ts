import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject } from '@angular/core';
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
  protected readonly settings = this.userSettingsApi.settings;
  protected readonly templates = inject(ResumeApi).templates();

  protected readonly options = computed<readonly SelectOption[]>(() =>
    this.templates.hasValue() ? this.templates.value().map(({ name }) => ({ value: name, label: name })) : [],
  );
  protected readonly shown = computed(
    () => (this.userSettingsApi.pending() ?? this.settings.value())?.defaultTemplate ?? '',
  );
  protected readonly outcome = this.userSettingsApi.outcome;
  protected readonly loadFailed = computed(() =>
    [this.settings, this.templates].some((resource) => resource.error() && !resource.isLoading()),
  );

  constructor() {
    if (!this.userSettingsApi.pending()) {
      this.settings.reload();
    }
    inject(DestroyRef).onDestroy(() => this.outcome.set(null));
  }

  protected choose(defaultTemplate: string): void {
    void this.userSettingsApi.save({ defaultTemplate });
  }

  protected retry(): void {
    for (const resource of [this.settings, this.templates]) {
      if (resource.error()) {
        resource.reload();
      }
    }
  }
}
