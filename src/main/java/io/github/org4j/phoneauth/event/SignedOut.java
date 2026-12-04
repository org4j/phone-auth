package io.github.org4j.phoneauth.event;

import java.util.UUID;

/** Published after a sign-out ends a phone's session. */
public record SignedOut(UUID accountId, String key) {}
