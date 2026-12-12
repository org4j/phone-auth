package io.github.org4j.phoneauth.service.impl;

import io.github.org4j.phoneauth.constant.PhoneAuthConstants;
import io.github.org4j.phoneauth.repository.DeviceChallengeRepository;
import org.springframework.scheduling.annotation.Scheduled;

public final class DeviceChallengePurge {

  private final DeviceChallengeRepository challenges;

  public DeviceChallengePurge(DeviceChallengeRepository challenges) {
    this.challenges = challenges;
  }

  @Scheduled(fixedDelayString = PhoneAuthConstants.CHALLENGE_PURGE_EVERY)
  public void purge() {
    challenges.deleteExpired();
  }
}
