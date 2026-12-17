package io.github.org4j.phoneauth.service;

import io.github.org4j.phoneauth.model.Challenge;
import io.github.org4j.phoneauth.model.DeviceKeyDto;
import io.github.org4j.phoneauth.model.SessionDto;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public interface AuthDeviceKeyService {

  Challenge createChallenge(String keyThumbprint);

  // Without a key, the device must already have one; with one, it must be that one.
  void register(UUID deviceId, String keyThumbprint, @Nullable DeviceKeyDto deviceKey);

  void sign(SessionDto session, String keyThumbprint, String challenge, String signature);

  Optional<Instant> findSignedAt(UUID sessionId);

  void purgeExpiredChallenges();
}
