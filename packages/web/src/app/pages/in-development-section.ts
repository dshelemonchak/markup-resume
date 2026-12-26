/** A section of the app that is not built yet. */
export type Section = 'masterFile';

/** Base name of the section's pictures in `public/illustrations/in-development/`. */
export const SECTION_PICTURES: Readonly<Record<Section, string>> = {
  masterFile: 'master-file',
};
