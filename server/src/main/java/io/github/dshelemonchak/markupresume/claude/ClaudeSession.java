package io.github.dshelemonchak.markupresume.claude;

import java.time.Instant;

/**
 * A Claude client connected to a user's MCP, as GET /api/v1/claude/sessions lists it (ClaudeSessionDto in the web
 * app). {@code client} is clientInfo.name from the MCP handshake ("claude-ai", "claude-code").
 */
public record ClaudeSession(String id, String client, String version, Instant connectedAt, Instant lastActivityAt) {}
