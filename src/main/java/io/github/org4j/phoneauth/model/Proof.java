package io.github.org4j.phoneauth.model;

import java.util.UUID;

public record Proof(String channel, UUID sendId) {}
