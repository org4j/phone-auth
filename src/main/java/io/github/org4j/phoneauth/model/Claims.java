package io.github.org4j.phoneauth.model;

import java.util.UUID;

public record Claims(UUID accountId, UUID phoneId, UUID sessionId, int level) {}
