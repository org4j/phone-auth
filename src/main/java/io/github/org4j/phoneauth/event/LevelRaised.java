package io.github.org4j.phoneauth.event;

import java.util.UUID;

public record LevelRaised(UUID accountId, UUID sessionId, int level) {}
