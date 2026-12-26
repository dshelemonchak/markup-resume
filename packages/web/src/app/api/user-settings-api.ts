import { HttpClient, httpResource } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';

const URL = '/api/v1/user/settings';
const REQUEST_TIMEOUT_MS = 10_000;

export interface UserSettingsDto {
  readonly defaultTemplate: string;
}

@Injectable({ providedIn: 'root' })
export class UserSettingsApi {
  private readonly http = inject(HttpClient);
  private lastSave: Promise<unknown> = Promise.resolve();

  readonly settings = httpResource<UserSettingsDto>(() => ({ url: URL, timeout: REQUEST_TIMEOUT_MS }));
  readonly pending = signal<UserSettingsDto | null>(null);
  readonly outcome = signal<'saved' | 'failed' | null>(null);

  async save(settings: UserSettingsDto): Promise<void> {
    const put = () =>
      firstValueFrom(this.http.put<UserSettingsDto>(URL, settings, { timeout: REQUEST_TIMEOUT_MS }));
    const save = this.lastSave.then(put, put);
    this.lastSave = save;
    this.pending.set(settings);
    this.outcome.set(null);
    let outcome: 'saved' | 'failed' = 'saved';
    try {
      this.settings.set(await save);
    } catch {
      outcome = 'failed';
    }
    if (this.lastSave === save) {
      this.pending.set(null);
      this.outcome.set(outcome);
    }
  }
}
