import { ChangeDetectionStrategy, Component, computed, input, output, signal } from '@angular/core';
import { TranslocoPipe } from '@jsverse/transloco';
import { Button } from '../../ui/button/button';
import { DummyMark } from '../../ui/dummy-mark/dummy-mark';
import { GlassPanel } from '../../ui/glass-panel/glass-panel';
import { SearchField } from '../../ui/search-field/search-field';
import { RESUME_TAGS, type ResumeListItem, type ResumeListState, type ResumeTag } from '../resume-list-item';
import { SidebarItem } from '../sidebar-item/sidebar-item';
import { TagFilter } from '../tag-filter/tag-filter';

/**
 * Left sidebar: search, pinned and other CVs, and the signed-in user with a way to sign out.
 * Presentational: the list comes in through inputs, selection goes out through outputs. Search is a placeholder for now.
 */
@Component({
  selector: 'mr-sidebar',
  imports: [Button, DummyMark, GlassPanel, SearchField, SidebarItem, TagFilter, TranslocoPipe],
  templateUrl: './sidebar.html',
  styleUrl: './sidebar.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Sidebar {
  readonly items = input.required<readonly ResumeListItem[]>();
  /** Says why the list is empty: not loaded yet, server down, or really no CVs. */
  readonly listState = input<ResumeListState>('ready');
  readonly selectedSlug = input<string | null>(null);
  /** The signed-in user's name; null while nobody is signed in. */
  readonly userName = input<string | null>(null);
  /** The last sign-out did not reach the server, so the user is still signed in. */
  readonly signOutFailed = input(false);
  readonly selectResume = output<string>();
  readonly signOut = output();
  readonly togglePinResume = output<string>();

  private readonly chosenTag = signal<ResumeTag | null>(null);

  protected readonly presentTags = computed(() =>
    RESUME_TAGS.filter((tag) => this.items().some((item) => item.tags.includes(tag))),
  );
  /** The chosen tag, or null (All) when no CV has it any more. */
  protected readonly activeTag = computed(() => {
    const tag = this.chosenTag();
    return tag !== null && this.presentTags().includes(tag) ? tag : null;
  });
  private readonly shown = computed(() => {
    const tag = this.activeTag();
    return tag === null ? this.items() : this.items().filter((item) => item.tags.includes(tag));
  });
  protected readonly pinned = computed(() => this.shown().filter((item) => item.pinned));
  protected readonly others = computed(() => this.shown().filter((item) => !item.pinned));

  protected selectTag(tag: ResumeTag | null): void {
    this.chosenTag.set(tag);
  }

  onTogglePinResume(slug: string): void {
    this.togglePinResume.emit(slug);
  }
}
