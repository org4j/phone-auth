package io.github.org4j.phoneauth.job;

import io.github.org4j.phoneauth.constant.PhoneAuthConstants;
import io.github.org4j.phoneauth.service.PhoneAuth;
import org.springframework.scheduling.annotation.Scheduled;

public final class RequestIdPurgeJob {

  private final PhoneAuth phoneAuth;

  public RequestIdPurgeJob(PhoneAuth phoneAuth) {
    this.phoneAuth = phoneAuth;
  }

  @Scheduled(
      fixedDelayString = PhoneAuthConstants.PURGE_EVERY,
      initialDelayString = PhoneAuthConstants.PURGE_EVERY)
  public void purge() {
    phoneAuth.purgeRequestIds();
  }
}
