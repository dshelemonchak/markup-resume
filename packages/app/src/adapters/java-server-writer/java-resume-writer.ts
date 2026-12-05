import type { CreateResumeDocumentResult, ResumeWriter, SaveResumeDocumentResult } from '../../app/index.ts';

/** What the Java server answers: the outcome under `result`, with the same names as the use cases' kinds. */
interface WriteOutcome {
  readonly result: string;
  readonly slug?: string;
  readonly number?: number;
  readonly basedOn?: number;
  readonly basedOnCurrent?: boolean;
  readonly bytes?: number;
  readonly limitBytes?: number;
  readonly problems?: readonly string[];
}

/**
 * Claude's writes, done by the Java server on the same database (server/README.md): it validates the document,
 * writes the revision and tells its own event stream, which is what the UI listens on. Temporary, until MCP
 * itself moves there. The route is internal to the Docker network; nothing outside can reach it.
 */
export function javaServerResumeWriter(serverUrl: string, userId: string): ResumeWriter {
  const write = async (path: string, body: Record<string, string>): Promise<WriteOutcome> => {
    const response = await fetch(new URL(path, serverUrl), {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ ownerId: userId, ...body }),
    });
    if (!response.ok) {
      throw new Error(`The Java server refused the write: ${response.status} ${await response.text()}`);
    }
    return (await response.json()) as WriteOutcome;
  };

  return {
    async save(address, html) {
      const outcome = await write(`/internal/resumes/${encodeURIComponent(address)}/document`, { html });
      switch (outcome.result) {
        case 'saved':
          return {
            kind: 'saved',
            slug: outcome.slug ?? address,
            number: outcome.number ?? 0,
            basedOn: outcome.basedOn ?? 0,
            basedOnCurrent: outcome.basedOnCurrent ?? true,
          };
        case 'unchanged':
        case 'not-found':
        case 'unknown-revision':
          return { kind: outcome.result };
        default:
          return rejection(outcome);
      }
    },

    async create(slug, html) {
      const outcome = await write('/internal/resumes', { slug, html });
      switch (outcome.result) {
        case 'created':
        case 'already-exists':
          return { kind: outcome.result };
        default:
          return rejection(outcome);
      }
    },
  };
}

/** The outcomes both writes share; an answer this app does not know is a bug, not something Claude can fix. */
function rejection(
  outcome: WriteOutcome,
): Extract<SaveResumeDocumentResult & CreateResumeDocumentResult, { kind: string }> {
  switch (outcome.result) {
    case 'invalid-slug':
      return { kind: 'invalid-slug' };
    case 'too-large':
      return { kind: 'too-large', bytes: outcome.bytes ?? 0, limitBytes: outcome.limitBytes ?? 0 };
    case 'invalid-document':
      return { kind: 'invalid-document', problems: outcome.problems ?? [] };
    default:
      throw new Error(`The Java server answered an unknown write outcome: ${outcome.result}`);
  }
}
