package io.github.org4j.phoneauth.service;

import java.util.UUID;

public interface AuthConsentService {

  void add(UUID accountId, String kind, String version, String deviceId, String address);
}
