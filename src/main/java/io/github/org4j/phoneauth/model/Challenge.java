package io.github.org4j.phoneauth.model;

import java.time.Instant;

public record Challenge(String value, Instant expiresAt) {}
