package io.github.org4j.phoneauth.service.impl;

import io.github.org4j.phoneauth.event.LevelRaised;
import io.github.org4j.phoneauth.event.SessionEnded;
import io.github.org4j.phoneauth.mapper.PhoneAuthMapper;
import io.github.org4j.phoneauth.model.SessionDto;
import io.github.org4j.phoneauth.repository.SessionRepository;
import io.github.org4j.phoneauth.repository.UserRepository;
import io.github.org4j.phoneauth.service.AuthSessionService;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.TransactionTemplate;

@RequiredArgsConstructor
public final class AuthSessionServiceImpl implements AuthSessionService {

  private final SessionRepository sessions;
  private final UserRepository users;
  private final TransactionTemplate transaction;
  private final ApplicationEventPublisher events;
  private final PhoneAuthMapper mapper;

  @Override
  public Optional<SessionDto> findOpen(UUID id) {
    return sessions.findOpenById(id).map(mapper::toSessionDto);
  }

  @Override
  public Optional<SessionDto> findOpen(UUID userId, String key) {
    return sessions.findOpenByUserIdAndKeyThumbprint(userId, key).map(mapper::toSessionDto);
  }

  @Override
  public Optional<SessionDto> findOpenByKey(String key) {
    return sessions.findOpenByKeyThumbprint(key).map(mapper::toSessionDto);
  }

  @Override
  public boolean end(UUID userId, UUID deviceId) {
    if (sessions.updateEndedAtByUserIdAndDeviceId(userId, deviceId, Instant.now()) == 0) {
      return false;
    }
    events.publishEvent(new SessionEnded(userId, deviceId));
    return true;
  }

  @Override
  public void endAll(UUID userId) {
    List<SessionDto> ended =
        Objects.requireNonNull(
            transaction.execute(
                status -> {
                  List<SessionDto> open =
                      sessions.findByUserIdAndEndedAtIsNull(userId).stream()
                          .map(mapper::toSessionDto)
                          .toList();
                  sessions.updateEndedAtByIdIn(
                      open.stream().map(SessionDto::id).toList(), Instant.now());
                  return open;
                }));
    ended.forEach(session -> events.publishEvent(new SessionEnded(userId, session.deviceId())));
  }

  @Override
  public boolean raiseLevel(UUID id, int level) {
    Optional<UUID> userId =
        Objects.requireNonNull(
            transaction.execute(
                status -> {
                  if (sessions.updateLevelById(id, level) == 0) {
                    return Optional.<UUID>empty();
                  }
                  UUID user = sessions.findUserIdById(id).orElseThrow();
                  users.updateHighestLevelById(user, level);
                  return Optional.of(user);
                }));
    userId.ifPresent(user -> events.publishEvent(new LevelRaised(user, id, level)));
    return userId.isPresent();
  }
}
