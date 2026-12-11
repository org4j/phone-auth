package io.github.org4j.phoneauth.model;

import java.util.UUID;

public record Session(UUID id, UUID accountId, UUID phoneId, int level) {}
