package io.github.org4j.phoneauth.event;

import java.util.UUID;

public record SignedOut(UUID accountId, String key) {}
