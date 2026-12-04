package io.github.org4j.phoneauth.event;

import io.github.org4j.phoneauth.enums.Closure;
import java.util.UUID;

/** Published after an account closes; its sessions have ended and its number is free. */
public record AccountClosed(UUID accountId, Closure closure) {}
