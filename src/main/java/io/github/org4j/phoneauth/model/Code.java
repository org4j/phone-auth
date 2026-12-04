package io.github.org4j.phoneauth.model;

import io.github.org4j.phoneauth.enums.Flow;
import java.time.Duration;
import java.util.Locale;
import java.util.UUID;

/**
 * A code for a channel to send.
 *
 * @param sendId this sending's id, which the step token carries: a channel may give it to its
 *     provider, so a later step can refer to what the provider checked
 */
public record Code(
    Flow flow,
    String phoneNumber,
    String value,
    Duration lifetime,
    Locale language,
    Device device,
    UUID sendId) {

  @Override
  public String toString() {
    return "Code[flow=" + flow + "]";
  }
}
