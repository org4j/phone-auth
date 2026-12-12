package io.github.org4j.phoneauth.service;

import io.github.org4j.phoneauth.model.Challenge;
import io.github.org4j.phoneauth.model.DeviceKey;
import io.github.org4j.phoneauth.model.Session;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public interface AuthDeviceKeyService {

  Challenge createChallenge(String keyThumbprint);

  // Without a key, the phone must already have one; with one, it must be that one.
  void register(UUID phoneId, String keyThumbprint, @Nullable DeviceKey deviceKey);

  void sign(Session session, String keyThumbprint, String challenge, String signature);

  Optional<Instant> findSignedAt(UUID sessionId);

  void purgeExpiredChallenges();
}
