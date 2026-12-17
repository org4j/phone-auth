package io.github.org4j.phoneauth.service.impl;

import io.github.org4j.phoneauth.enums.ClosureReason;
import io.github.org4j.phoneauth.event.UserClosed;
import io.github.org4j.phoneauth.mapper.PhoneAuthMapper;
import io.github.org4j.phoneauth.model.UserDto;
import io.github.org4j.phoneauth.repository.SessionRepository;
import io.github.org4j.phoneauth.repository.UserRepository;
import io.github.org4j.phoneauth.service.AuthUserService;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.TransactionTemplate;

@RequiredArgsConstructor
public final class AuthUserServiceImpl implements AuthUserService {

  private final UserRepository users;
  private final SessionRepository sessions;
  private final TransactionTemplate transaction;
  private final ApplicationEventPublisher events;
  private final PhoneAuthMapper mapper;

  @Override
  public Optional<UserDto> findOpen(UUID userId) {
    return users.findByIdAndClosedAtIsNull(userId).map(mapper::toUserDto);
  }

  @Override
  public boolean close(UUID userId, ClosureReason reason) {
    boolean closed =
        Boolean.TRUE.equals(
            transaction.execute(
                status -> {
                  Instant now = Instant.now();
                  if (users.updateClosedAtById(userId, now) == 0) {
                    return false;
                  }
                  sessions.updateEndedAtByUserId(userId, now);
                  return true;
                }));
    if (closed) {
      events.publishEvent(new UserClosed(userId, reason));
    }
    return closed;
  }

  @Override
  public void raiseLevel(UUID userId, int level) {
    users.updateHighestLevelById(userId, level);
  }
}
