import { inject } from '@angular/core';
import { toObservable } from '@angular/core/rxjs-interop';
import { Router, type CanActivateFn } from '@angular/router';
import { filter, map, take } from 'rxjs';
import { ResumeApi } from './resume-api';

/** Lets a signed-in user through once the current user is known; a signed-out one goes to the landing page. */
export const signedInGuard: CanActivateFn = () => {
  const api = inject(ResumeApi);
  const router = inject(Router);
  return toObservable(api.currentUser.status).pipe(
    filter((status) => status !== 'loading' && status !== 'reloading'),
    take(1),
    map(() => (api.signedOut() ? router.parseUrl('/') : true)),
  );
};
