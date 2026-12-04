package io.github.org4j.phoneauth;

import java.util.UUID;

/** Published after a password change or a recovery commits. */
public record PasswordChanged(UUID accountId, boolean recovered) {}
