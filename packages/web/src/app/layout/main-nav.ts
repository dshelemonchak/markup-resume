/** One entry of the main navigation. */
export interface MainNavLink {
  readonly path: string;
  /** Transloco key of the label. */
  readonly label: string;
  /** Bootstrap icon of the phone's tab bar, without the `bi-` prefix. */
  readonly icon: string;
}

/**
 * The main pages, in the order of the header and of the phone's tab bar.
 * t(nav.applications, nav.cvs, nav.masterFile, nav.templates)
 */
export const MAIN_NAV: readonly MainNavLink[] = [
  { path: '/applications', label: 'nav.applications', icon: 'briefcase' },
  { path: '/cvs', label: 'nav.cvs', icon: 'file-earmark-text' },
  { path: '/master-file', label: 'nav.masterFile', icon: 'layers' },
  { path: '/templates', label: 'nav.templates', icon: 'grid' },
];
