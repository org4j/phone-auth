package io.github.org4j.phoneauth.service.impl;

import io.github.org4j.attestation.service.KeyAttestation;
import io.github.org4j.attestation.service.KeyAttestations;
import io.github.org4j.error.exception.GeneralException;
import io.github.org4j.phoneauth.constant.PhoneAuthConstants;
import io.github.org4j.phoneauth.crypto.KeyedHash;
import io.github.org4j.phoneauth.entity.DeviceChallenge;
import io.github.org4j.phoneauth.enums.PhoneAuthExceptionStatus;
import io.github.org4j.phoneauth.model.Challenge;
import io.github.org4j.phoneauth.model.DeviceKeyDto;
import io.github.org4j.phoneauth.model.SessionDto;
import io.github.org4j.phoneauth.repository.DeviceChallengeRepository;
import io.github.org4j.phoneauth.repository.DeviceKeyRepository;
import io.github.org4j.phoneauth.repository.SessionSignatureRepository;
import io.github.org4j.phoneauth.service.AuthDeviceKeyService;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.interfaces.ECPublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;

@Slf4j
public final class AuthDeviceKeyServiceImpl implements AuthDeviceKeyService {

  private final DeviceKeyRepository keys;
  private final DeviceChallengeRepository challenges;
  private final SessionSignatureRepository signatures;
  private final KeyAttestations attestations;
  private final KeyedHash hash;
  private final SecureRandom random = new SecureRandom();

  public AuthDeviceKeyServiceImpl(
      DeviceKeyRepository keys,
      DeviceChallengeRepository challenges,
      SessionSignatureRepository signatures,
      KeyAttestations attestations,
      KeyedHash hash) {
    this.keys = keys;
    this.challenges = challenges;
    this.signatures = signatures;
    this.attestations = attestations;
    this.hash = hash;
  }

  @Override
  public Challenge createChallenge(String keyThumbprint) {
    byte[] bytes = new byte[PhoneAuthConstants.CHALLENGE_BYTES];
    random.nextBytes(bytes);
    String challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    Instant expiresAt = Instant.now().plus(PhoneAuthConstants.CHALLENGE_LIFETIME);
    challenges.saveAndFlush(new DeviceChallenge(hash.of(challenge), keyThumbprint, expiresAt));
    return new Challenge(challenge, expiresAt);
  }

  @Override
  public void register(UUID phoneId, String keyThumbprint, @Nullable DeviceKeyDto deviceKey) {
    Optional<String> registered = keys.findPublicKeyByPhoneId(phoneId);
    if (deviceKey == null) {
      if (registered.isEmpty()) {
        throw invalid();
      }
      return;
    }
    if (registered.isPresent()) {
      if (!registered.get().equals(deviceKey.publicKey())) {
        throw invalid();
      }
      return;
    }
    PublicKey publicKey = publicKey(deviceKey.publicKey());
    KeyAttestation attestation =
        attestations
            .find(deviceKey.platform())
            .orElseThrow(
                () -> {
                  log.error("Device key attestation is not set up for {}", deviceKey.platform());
                  return invalid();
                });
    attestation.verify(publicKey, deviceKey.attestation(), bound(keyThumbprint, publicKey));
    // A concurrent registration won: only the same key is accepted.
    if (keys.insert(phoneId, deviceKey.publicKey(), deviceKey.attestation(), Instant.now()) == 0
        && !keys.findPublicKeyByPhoneId(phoneId).orElseThrow().equals(deviceKey.publicKey())) {
      throw invalid();
    }
  }

  @Override
  public void sign(SessionDto session, String keyThumbprint, String challenge, String signature) {
    if (challenges.deleteUnexpiredByChallengeHashAndKeyThumbprint(
            hash.of(challenge), keyThumbprint, Instant.now())
        == 0) {
      throw invalid();
    }
    String registered =
        keys.findPublicKeyByPhoneId(session.phoneId())
            .orElseThrow(AuthDeviceKeyServiceImpl::invalid);
    if (!verified(publicKey(registered), challenge, signature)) {
      throw invalid();
    }
    signatures.upsert(session.id(), Instant.now());
  }

  @Override
  public Optional<Instant> findSignedAt(UUID sessionId) {
    return signatures.findSignedAtBySessionId(sessionId);
  }

  private static PublicKey publicKey(String encoded) {
    try {
      PublicKey key =
          KeyFactory.getInstance(PhoneAuthConstants.DEVICE_KEY_ALGORITHM)
              .generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(encoded)));
      if (!(key instanceof ECPublicKey ec)
          || ec.getParams().getCurve().getField().getFieldSize()
              != PhoneAuthConstants.DEVICE_KEY_CURVE_BITS) {
        throw invalid();
      }
      return key;
    } catch (GeneralSecurityException | IllegalArgumentException e) {
      throw invalid();
    }
  }

  private static boolean verified(PublicKey key, String challenge, String signed) {
    try {
      Signature signature = Signature.getInstance(PhoneAuthConstants.DEVICE_SIGNATURE_ALGORITHM);
      signature.initVerify(key);
      signature.update(challenge.getBytes(StandardCharsets.UTF_8));
      return signature.verify(Base64.getDecoder().decode(signed));
    } catch (GeneralSecurityException | IllegalArgumentException e) {
      return false;
    }
  }

  // The attestation's challenge ties the hardware key to the DPoP key it signs in with.
  private static byte[] bound(String keyThumbprint, PublicKey key) {
    try {
      MessageDigest digest = MessageDigest.getInstance(PhoneAuthConstants.KEY_BINDING_DIGEST);
      digest.update(keyThumbprint.getBytes(StandardCharsets.UTF_8));
      return digest.digest(key.getEncoded());
    } catch (GeneralSecurityException e) {
      throw new GeneralException(PhoneAuthExceptionStatus.SESSION_INVALID, e);
    }
  }

  private static GeneralException invalid() {
    return new GeneralException(PhoneAuthExceptionStatus.SESSION_INVALID);
  }

  @Override
  public void purgeExpiredChallenges() {
    challenges.deleteExpired(Instant.now());
  }
}
