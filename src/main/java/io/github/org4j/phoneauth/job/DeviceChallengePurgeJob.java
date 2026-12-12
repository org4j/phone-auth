package io.github.org4j.phoneauth.job;

import io.github.org4j.phoneauth.constant.PhoneAuthConstants;
import io.github.org4j.phoneauth.service.AuthDeviceKeyService;
import org.springframework.scheduling.annotation.Scheduled;

public final class DeviceChallengePurgeJob {

  private final AuthDeviceKeyService deviceKeys;

  public DeviceChallengePurgeJob(AuthDeviceKeyService deviceKeys) {
    this.deviceKeys = deviceKeys;
  }

  @Scheduled(fixedDelayString = PhoneAuthConstants.CHALLENGE_PURGE_EVERY)
  public void purge() {
    deviceKeys.purgeExpiredChallenges();
  }
}
