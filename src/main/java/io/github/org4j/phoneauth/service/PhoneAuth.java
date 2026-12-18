package io.github.org4j.phoneauth.service;

import io.github.org4j.phoneauth.enums.Flow;
import io.github.org4j.phoneauth.model.Claims;
import io.github.org4j.phoneauth.model.Closure;
import io.github.org4j.phoneauth.model.CodeCheck;
import io.github.org4j.phoneauth.model.CodeRequest;
import io.github.org4j.phoneauth.model.FlowToken;
import io.github.org4j.phoneauth.model.PasswordChange;
import io.github.org4j.phoneauth.model.Proof;
import io.github.org4j.phoneauth.model.Recovery;
import io.github.org4j.phoneauth.model.SignIn;
import io.github.org4j.phoneauth.model.SignUp;
import io.github.org4j.phoneauth.model.Ticket;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public interface PhoneAuth {

  Instant sendCode(CodeRequest request);

  FlowToken verifyCode(CodeCheck check);

  void signUp(SignUp signUp);

  Ticket signIn(SignIn signIn);

  void signOut(UUID userId, String key);

  void updatePassword(PasswordChange change);

  Ticket recoverPassword(Recovery recovery);

  Ticket recoverPassword(Recovery recovery, Proof proof);

  Proof spendFlowToken(Flow flow, String phoneNumber, String key, String flowToken);

  void updateLanguage(UUID userId, String key, Locale language);

  List<UUID> findUserIds(String phoneNumber);

  void close(Closure closure);

  Claims redeemTicket(String ticket, String key);

  Claims verifyRefresh(UUID userId, UUID sessionId, String key);

  void purgeRequestIds();
}
