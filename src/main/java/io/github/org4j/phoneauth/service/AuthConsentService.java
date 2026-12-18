package io.github.org4j.phoneauth.service;

import java.util.UUID;

public interface AuthConsentService {

  void add(UUID userId, String kind, String version, String key, String address);
}
