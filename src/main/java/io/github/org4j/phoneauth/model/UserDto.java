package io.github.org4j.phoneauth.model;

import java.util.Locale;
import java.util.UUID;

public record UserDto(UUID id, Locale language, int highestLevel) {}
