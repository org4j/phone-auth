package io.github.org4j.phoneauth.event;

import io.github.org4j.phoneauth.enums.ClosureReason;
import java.util.UUID;

public record UserClosed(UUID userId, ClosureReason reason) {}
