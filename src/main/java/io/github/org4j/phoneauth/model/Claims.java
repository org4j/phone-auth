package io.github.org4j.phoneauth.model;

import java.util.UUID;

public record Claims(UUID userId, UUID deviceId, UUID sessionId, int level) {}
