import { httpResource } from '@angular/common/http';
import { Injectable, effect, inject, untracked } from '@angular/core';
import type { Application } from '../pages/application';
import { ResumeApi } from './resume-api';

const REQUEST_TIMEOUT_MS = 10_000;
const RETRY_MS = 5_000;

/** The signed-in user's applications, GET /api/v1/applications; a failed request is tried again every few seconds. */
@Injectable({ providedIn: 'root' })
export class ApplicationApi {
  private readonly resumeApi = inject(ResumeApi);

  readonly applications = httpResource<readonly Application[]>(() =>
    this.resumeApi.currentUser.hasValue()
      ? { url: '/api/v1/applications', timeout: REQUEST_TIMEOUT_MS }
      : undefined,
  );

  constructor() {
    effect(() => {
      if (this.resumeApi.applicationsRevision() > 0) {
        untracked(() => this.applications.reload());
      }
    });
    effect((onCleanup) => {
      if (this.applications.status() !== 'error') {
        return;
      }
      const timer = setTimeout(() => this.applications.reload(), RETRY_MS);
      onCleanup(() => clearTimeout(timer));
    });
  }
}
