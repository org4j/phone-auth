package io.github.org4j.phoneauth.event;

import java.util.UUID;

public record SessionEnded(UUID userId, UUID deviceId) {}
