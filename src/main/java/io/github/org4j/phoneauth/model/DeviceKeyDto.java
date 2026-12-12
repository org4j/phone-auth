package io.github.org4j.phoneauth.model;

import io.github.org4j.attestation.enums.Platform;

public record DeviceKeyDto(Platform platform, String publicKey, String attestation) {}
