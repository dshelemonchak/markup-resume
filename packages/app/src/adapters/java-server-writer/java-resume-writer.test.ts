import { afterEach, describe, expect, it, vi } from 'vitest';
import { javaServerResumeWriter } from './java-resume-writer.ts';

/** A server that answers this outcome, and the request it was given. */
function serverAnswering(outcome: unknown, status = 200) {
  const calls: { url: string; body: unknown }[] = [];
  vi.stubGlobal('fetch', (url: URL, request: { body: string }) => {
    calls.push({ url: url.toString(), body: JSON.parse(request.body) });
    return Promise.resolve(
      new Response(JSON.stringify(outcome), { status, headers: { 'Content-Type': 'application/json' } }),
    );
  });
  return { calls, writer: javaServerResumeWriter('http://server:8080', 'owner-1') };
}

afterEach(() => {
  vi.unstubAllGlobals();
});

describe('javaServerResumeWriter', () => {
  it('sends a new CV to the internal route, for the user it writes for', async () => {
    const { calls, writer } = serverAnswering({ result: 'created' });

    expect(await writer.create('senior-angular', '<html></html>')).toEqual({ kind: 'created' });
    expect(calls).toEqual([
      {
        url: 'http://server:8080/internal/resumes',
        body: { ownerId: 'owner-1', slug: 'senior-angular', html: '<html></html>' },
      },
    ]);
  });

  it('writes a revision by address and passes on what it was based on', async () => {
    const { calls, writer } = serverAnswering({
      result: 'saved',
      slug: 'senior-angular',
      number: 8,
      basedOn: 7,
      basedOnCurrent: false,
    });

    expect(await writer.save('senior-angular@7', '<html></html>')).toEqual({
      kind: 'saved',
      slug: 'senior-angular',
      number: 8,
      basedOn: 7,
      basedOnCurrent: false,
    });
    expect(calls[0]?.url).toBe('http://server:8080/internal/resumes/senior-angular%407/document');
  });

  it('passes on the outcomes Claude can act on', async () => {
    expect(await serverAnswering({ result: 'unchanged' }).writer.save('a', 'x')).toEqual({
      kind: 'unchanged',
    });
    vi.unstubAllGlobals();
    expect(await serverAnswering({ result: 'not-found' }).writer.save('a', 'x')).toEqual({
      kind: 'not-found',
    });
    vi.unstubAllGlobals();
    expect(await serverAnswering({ result: 'already-exists' }).writer.create('a', 'x')).toEqual({
      kind: 'already-exists',
    });
    vi.unstubAllGlobals();
    expect(
      await serverAnswering({ result: 'invalid-document', problems: ['No doctype.'] }).writer.create(
        'a',
        'x',
      ),
    ).toEqual({ kind: 'invalid-document', problems: ['No doctype.'] });
    vi.unstubAllGlobals();
    expect(
      await serverAnswering({ result: 'too-large', bytes: 3, limitBytes: 2 }).writer.save('a', 'x'),
    ).toEqual({ kind: 'too-large', bytes: 3, limitBytes: 2 });
  });

  it('fails loudly when the server refuses the write or answers something unknown', async () => {
    await expect(serverAnswering({ error: 'boom' }, 500).writer.create('a', 'x')).rejects.toThrow('500');
    vi.unstubAllGlobals();
    await expect(serverAnswering({ result: 'who-knows' }).writer.save('a', 'x')).rejects.toThrow('who-knows');
  });
});
