package io.github.org4j.phoneauth.model;

import java.util.UUID;

public record PhoneDto(UUID id, UUID accountId, String keyThumbprint, String deviceId) {}
