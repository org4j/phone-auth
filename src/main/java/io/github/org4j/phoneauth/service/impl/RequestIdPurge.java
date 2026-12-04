package io.github.org4j.phoneauth.service.impl;

import io.github.org4j.idempotency.Idempotency;
import io.github.org4j.phoneauth.constant.PhoneAuthConstants;
import java.time.Duration;
import java.time.Instant;
import org.springframework.scheduling.annotation.Scheduled;

/** Forgets request ids older than their lifetime, when the app has scheduling on. */
public final class RequestIdPurge {

  private final Idempotency idempotency;
  private final Duration lifetime;

  public RequestIdPurge(Idempotency idempotency, Duration lifetime) {
    this.idempotency = idempotency;
    this.lifetime = lifetime;
  }

  @Scheduled(
      fixedDelayString = PhoneAuthConstants.PURGE_EVERY,
      initialDelayString = PhoneAuthConstants.PURGE_EVERY)
  public void purge() {
    idempotency.purgeBefore(Instant.now().minus(lifetime));
  }
}
