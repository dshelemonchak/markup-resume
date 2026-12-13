import { HttpErrorResponse } from '@angular/common/http';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  ElementRef,
  afterNextRender,
  computed,
  inject,
  linkedSignal,
  signal,
  viewChild,
} from '@angular/core';
import { Router } from '@angular/router';
import { TranslocoPipe } from '@jsverse/transloco';
import { Button } from '../../ui/button/button';
import { ResumeApi, type PdfProblemDto } from '../../api/resume-api';
import { toResumeListItem } from '../../api/to-resume-list-item';
import { injectLocale } from '../../i18n/i18n';
import { ClaudeConnection } from '../../layout/claude-connection';
import { ConnectClaude } from '../../layout/connect-claude/connect-claude';
import { DocumentCanvas } from '../../layout/document-canvas/document-canvas';
import type { DocumentInfo } from '../../layout/document-info';
import { DocumentFooter } from '../../layout/document-footer/document-footer';
import { DocumentHeader } from '../../layout/document-header/document-header';
import { ExportReport } from '../../layout/export-report/export-report';
import type { PreviewMode } from '../../layout/preview-mode';
import type { ResumeListState } from '../../layout/resume-list-item';
import { Sidebar } from '../../layout/sidebar/sidebar';
import { PinchZoom } from '../../ui/pinch-zoom/pinch-zoom';
import type { ZoomSetting } from '../../ui/zoom';

/** Main screen: CVs from the local server on the left; top bar, the selected CV and the status bar on the right. */
@Component({
  selector: 'mr-workspace',
  imports: [
    Button,
    ConnectClaude,
    DocumentCanvas,
    DocumentFooter,
    DocumentHeader,
    ExportReport,
    PinchZoom,
    Sidebar,
    TranslocoPipe,
  ],
  templateUrl: './workspace.html',
  styleUrl: './workspace.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Workspace {
  private readonly api = inject(ResumeApi);
  private readonly locale = injectLocale();
  private readonly router = inject(Router);

  // value() throws while a resource is in its error state (server down), so read it only when there is one.
  protected readonly resumes = computed(() =>
    (this.api.resumes.hasValue() ? this.api.resumes.value() : []).map((resume) =>
      toResumeListItem(resume, this.locale()),
    ),
  );
  protected readonly listState = computed<ResumeListState>(() => {
    if (this.api.signedOut()) {
      return 'signed-out';
    }
    const error = this.api.currentUser.error() ?? this.api.resumes.error();
    if (error !== undefined) {
      return isUnreachable(error) ? 'unreachable' : 'failed';
    }
    return this.api.resumes.hasValue() ? 'ready' : 'loading';
  });

  /** The signed-in user's name, for the sidebar. */
  protected readonly userName = computed(() =>
    this.api.currentUser.hasValue() ? this.api.currentUser.value().name : null,
  );
  /** The last sign-out did not reach the server: the session is still open. */
  protected readonly signOutFailed = signal(false);

  /** Connected Claude sessions, for the way to connect it while there are no CVs yet. */
  protected readonly claude = inject(ClaudeConnection);

  /** Keeps the user's choice while it still exists after a reload; otherwise the first CV. */
  protected readonly selectedSlug = linkedSignal<readonly { slug: string }[], string | null>({
    source: this.resumes,
    computation: (resumes, previous) =>
      previous && resumes.some((resume) => resume.slug === previous.value)
        ? previous.value
        : (resumes[0]?.slug ?? null),
  });
  protected readonly selectedResume = computed(
    () => this.resumes().find((resume) => resume.slug === this.selectedSlug()) ?? null,
  );
  protected readonly documentSrc = computed(() => {
    const slug = this.selectedSlug();
    return slug ? this.api.documentUrl(slug, this.api.revision(), this.mode()) : null;
  });

  /**
   * The one pane a phone shows: the CV list, or the selected CV. Without a CV to show, the document area takes
   * the screen, as it holds the way to sign in or to connect Claude. Wider screens show both.
   */
  protected readonly phonePane = signal<'list' | 'document'>('list');
  protected readonly documentShown = computed(() => this.phonePane() === 'document' || !this.documentSrc());

  protected readonly exporting = signal(false);
  protected readonly exportProblems = signal<readonly PdfProblemDto[]>([]);
  protected readonly exportFailure = signal<string | null>(null);
  private readonly exportReport = viewChild.required(ExportReport);
  /** The preview, while a CV is shown: a pinch over the document column zooms into its place on the sheet. */
  protected readonly canvas = viewChild(DocumentCanvas);

  protected readonly mode = signal<PreviewMode>('visual');
  protected readonly zoom = signal<ZoomSetting>('fit');
  protected readonly documentInfo = signal<DocumentInfo | null>(null);

  /** Heights of the floating header and status bar; the document area keeps this much clear. */
  protected readonly headerHeight = signal(0);
  protected readonly footerHeight = signal(0);
  private readonly header = viewChild.required<DocumentHeader, ElementRef<HTMLElement>>(DocumentHeader, {
    read: ElementRef,
  });
  private readonly footer = viewChild.required<DocumentFooter, ElementRef<HTMLElement>>(DocumentFooter, {
    read: ElementRef,
  });

  constructor() {
    const destroyRef = inject(DestroyRef);

    afterNextRender(() => {
      const observer = new ResizeObserver(() => {
        this.headerHeight.set(this.header().nativeElement.getBoundingClientRect().height);
        this.footerHeight.set(this.footer().nativeElement.getBoundingClientRect().height);
      });
      observer.observe(this.header().nativeElement);
      observer.observe(this.footer().nativeElement);
      destroyRef.onDestroy(() => observer.disconnect());
    });
  }

  /**
   * Exports the selected CV in the version on screen (Visual or ATS); when the PDF check finds problems, shows them
   * instead (unless forced).
   */
  protected async exportPdf(force = false): Promise<void> {
    const slug = this.selectedSlug();
    if (!slug || this.exporting()) return;
    this.exporting.set(true);
    try {
      const result = await this.api.exportPdf(slug, force, this.mode());
      if (result.kind === 'downloaded') return;
      this.exportProblems.set(result.kind === 'problems' ? result.problems : []);
      this.exportFailure.set(result.kind === 'failed' ? result.message : null);
      this.exportReport().open();
    } finally {
      this.exporting.set(false);
    }
  }

  protected openResume(slug: string): void {
    this.selectedSlug.set(slug);
    this.phonePane.set('document');
  }

  protected async signOut(): Promise<void> {
    this.signOutFailed.set(false);
    try {
      await this.api.signOut();
    } catch (error) {
      console.error(error);
      this.signOutFailed.set(true);
      return;
    }
    await this.router.navigate(['/']);
  }

  protected async togglePinResume(slug: string): Promise<void> {
    try {
      await this.api.togglePin(slug);
    } catch (error) {
      console.error(error);
    }
  }
}

/**
 * No answer at all (status 0: refused, dropped or timed out), or the dev proxy's answer for a server that is
 * down. Any other error comes from a running server.
 */
function isUnreachable(error: Error): boolean {
  return !(error instanceof HttpErrorResponse) || [0, 502, 503, 504].includes(error.status);
}
