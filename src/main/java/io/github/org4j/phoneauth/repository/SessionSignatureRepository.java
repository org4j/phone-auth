package io.github.org4j.phoneauth.repository;

import io.github.org4j.phoneauth.entity.SessionSignature;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface SessionSignatureRepository extends Repository<SessionSignature, UUID> {

  @Query("select s.signedAt from SessionSignature s where s.sessionId = :sessionId")
  Optional<Instant> findSignedAtBySessionId(@Param("sessionId") UUID sessionId);

  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Transactional
  @Query(
      nativeQuery = true,
      value =
          "INSERT INTO {h-schema}session_signature (session_id, signed_at) VALUES (:sessionId, :now)"
              + " ON CONFLICT (session_id) DO UPDATE SET signed_at = EXCLUDED.signed_at")
  void upsert(@Param("sessionId") UUID sessionId, @Param("now") Instant now);
}
