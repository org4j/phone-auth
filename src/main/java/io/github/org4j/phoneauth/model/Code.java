package io.github.org4j.phoneauth.model;

import io.github.org4j.phoneauth.enums.Flow;
import java.time.Duration;
import java.util.Locale;
import java.util.UUID;

public record Code(
    Flow flow,
    String phoneNumber,
    String value,
    Duration lifetime,
    Locale language,
    DeviceInfo device,
    UUID sendId) {

  @Override
  public String toString() {
    return "Code[flow=" + flow + "]";
  }
}
