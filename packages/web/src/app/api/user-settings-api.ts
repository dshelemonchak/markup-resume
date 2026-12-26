import { HttpClient, type HttpResourceRef, httpResource } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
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

  settings(): HttpResourceRef<UserSettingsDto | undefined> {
    return httpResource<UserSettingsDto>(() => ({ url: URL, timeout: REQUEST_TIMEOUT_MS }));
  }

  save(settings: UserSettingsDto): Promise<UserSettingsDto> {
    const put = () =>
      firstValueFrom(this.http.put<UserSettingsDto>(URL, settings, { timeout: REQUEST_TIMEOUT_MS }));
    const save = this.lastSave.then(put, put);
    this.lastSave = save;
    return save;
  }
}
