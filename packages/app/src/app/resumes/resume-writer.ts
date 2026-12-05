import {
  createResumeDocument,
  type CreateResumeDocumentResult,
  type ResumeDocumentDependencies,
  saveResumeDocument,
  type SaveResumeDocumentResult,
} from './resumes.ts';

/**
 * Where Claude's writes go. Temporary: while the Java server takes MCP over, this process still answers Claude
 * but the writing happens there, so that server's event stream hears every change (server/README.md).
 */
export interface ResumeWriter {
  save(address: string, html: string): Promise<SaveResumeDocumentResult>;
  create(slug: string, html: string): Promise<CreateResumeDocumentResult>;
}

/** The writer of this process: the use cases on the database this app is connected to. */
export function localResumeWriter(dependencies: ResumeDocumentDependencies): ResumeWriter {
  return {
    save: (address, html) => saveResumeDocument(dependencies, address, html, 'claude'),
    create: (slug, html) => createResumeDocument(dependencies, slug, html, 'claude'),
  };
}
