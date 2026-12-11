package io.github.org4j.phoneauth.event;

import io.github.org4j.phoneauth.enums.Closure;
import java.util.UUID;

public record AccountClosed(UUID accountId, Closure closure) {}
