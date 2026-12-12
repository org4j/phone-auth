package io.github.org4j.phoneauth.model;

import java.util.UUID;

public record SessionDto(UUID id, UUID accountId, UUID phoneId, int level) {}
