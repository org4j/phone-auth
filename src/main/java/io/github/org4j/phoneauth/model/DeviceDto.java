package io.github.org4j.phoneauth.model;

import java.util.UUID;

public record DeviceDto(UUID id, UUID userId, String keyThumbprint) {}
