package io.github.org4j.phoneauth.event;

import java.util.UUID;

public record PasswordChanged(UUID accountId, boolean recovered) {}
