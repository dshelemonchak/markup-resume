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

  async save(settings: UserSettingsDto): Promise<void> {
    const put = () =>
      firstValueFrom(this.http.put<UserSettingsDto>(URL, settings, { timeout: REQUEST_TIMEOUT_MS }));
    const save = this.lastSave.then(put, put);
    this.lastSave = save;
    this.pending.set(settings);
    try {
      this.settings.set(await save);
    } finally {
      if (this.lastSave === save) {
        this.pending.set(null);
      }
    }
  }
}
