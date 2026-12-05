package io.github.dshelemonchak.markupresume.user;

/** Who signed in, as GitHub's GET /user tells it: the id never changes, the name and email may be missing. */
public record GitHubAccount(String id, String name, String email) {}
