package io.github.org4j.phoneauth.model;

import java.util.UUID;

public record Phone(UUID id, UUID accountId, String keyThumbprint, String deviceId) {}
