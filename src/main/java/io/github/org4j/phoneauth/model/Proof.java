package io.github.org4j.phoneauth.model;

import java.util.UUID;

/** How a sign-in's code was sent: through which channel, and with which send id. */
public record Proof(String channel, UUID sendId) {}
