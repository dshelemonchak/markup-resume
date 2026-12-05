// Application layer: use cases orchestrating domain logic through ports.
// May import from the domain layer only (ADR-0010).
export {
  createResumeDocument,
  type CreateResumeDocumentResult,
  type ResumeDocumentDependencies,
  type ReadResumeDocumentResult,
  readResumeDocument,
  listResumes,
  MAX_RESUME_DOCUMENT_BYTES,
  saveResumeDocument,
  type SaveResumeDocumentResult,
  toggleResumePin,
  type ToggleResumePinResult,
} from './resumes/resumes.ts';
export { localResumeWriter, type ResumeWriter } from './resumes/resume-writer.ts';
export { type ClaudeSession, ClaudeSessions } from './claude/claude-sessions.ts';
export {
  exportResumePdf,
  type ExportResumePdfResult,
  type PdfExportDependencies,
  pdfFileName,
} from './pdf-export/export-pdf.ts';
export { type ResumeChangeNotifier, ResumeChanges } from './resume-changes/resume-changes.ts';
export {
  completeSignIn,
  type CompleteSignInResult,
  resolveSession,
  type SignInDependencies,
  signOut,
  startSignIn,
} from './sign-in/sign-in.ts';
export {
  approveAuthorization,
  type AuthorizationRequest,
  checkAuthorizationRequest,
  type CheckAuthorizationResult,
  denyAuthorization,
  exchangeToken,
  type ExchangeTokenResult,
  type IssuedTokens,
  type OAuthDependencies,
  type OAuthFailure,
  registerClient,
  type RegisterClientResult,
  verifyAccessToken,
} from './oauth/oauth.ts';
export { purgeEndedRecords, type PurgeEndedRecordsDependencies } from './maintenance/purge-ended-records.ts';
