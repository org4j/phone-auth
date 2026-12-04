package io.github.org4j.phoneauth.model;

import io.github.org4j.phoneauth.enums.Flow;
import java.util.Locale;
import java.util.UUID;

/**
 * A code for a flow, sent only through the named channel; a repeat with the same request id gets
 * the first answer.
 *
 * @param key the thumbprint of the phone's DPoP key: the code works only with it
 */
public record CodeRequest(
    Flow flow,
    String phoneNumber,
    String channel,
    String key,
    Locale language,
    Device device,
    UUID requestId) {

  @Override
  public String toString() {
    return "CodeRequest[flow=" + flow + ", channel=" + channel + "]";
  }
}
