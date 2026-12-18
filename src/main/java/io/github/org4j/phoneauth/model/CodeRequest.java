package io.github.org4j.phoneauth.model;

import io.github.org4j.phoneauth.enums.Flow;
import java.util.Locale;
import java.util.UUID;

public record CodeRequest(
    Flow flow,
    String phoneNumber,
    String channel,
    String key,
    Locale language,
    DeviceInfo device,
    UUID requestId) {

  @Override
  public String toString() {
    return "CodeRequest[flow=" + flow + ", channel=" + channel + "]";
  }
}
