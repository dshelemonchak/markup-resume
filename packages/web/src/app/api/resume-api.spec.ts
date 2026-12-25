import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Injector, runInInjectionContext, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { ResumeApi } from './resume-api';

describe('ResumeApi', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
  });

  it('loads the content of the slug again on a change, and the templates', () => {
    const api = TestBed.inject(ResumeApi);
    const http = TestBed.inject(HttpTestingController);
    const slug = signal('a b');
    runInInjectionContext(TestBed.inject(Injector), () => {
      api.resumeContent(slug);
      api.templates();
    });
    TestBed.tick();
    http.expectOne('/api/v1/resumes/a%20b/content').flush(null);
    http.expectOne('/api/v1/templates').flush([]);

    api.revision.set(1);
    TestBed.tick();
    http.expectOne('/api/v1/resumes/a%20b/content');

    slug.set('other');
    TestBed.tick();
    http.expectOne('/api/v1/resumes/other/content');
  });
});
