package io.github.org4j.phoneauth.model;

import java.util.UUID;

/** What the token server puts in a session's tokens. */
public record Claims(UUID accountId, UUID phoneId, UUID sessionId, int level) {}
