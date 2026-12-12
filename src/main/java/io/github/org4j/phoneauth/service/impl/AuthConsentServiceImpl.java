package io.github.org4j.phoneauth.service.impl;

import io.github.org4j.phoneauth.entity.Consent;
import io.github.org4j.phoneauth.repository.ConsentRepository;
import io.github.org4j.phoneauth.service.AuthConsentService;
import java.util.UUID;

public final class AuthConsentServiceImpl implements AuthConsentService {

  private final ConsentRepository consents;

  public AuthConsentServiceImpl(ConsentRepository consents) {
    this.consents = consents;
  }

  @Override
  public void add(UUID accountId, String kind, String version, String deviceId, String address) {
    consents.saveAndFlush(
        new Consent(UUID.randomUUID(), accountId, kind, version, deviceId, address));
  }
}
