package io.github.org4j.phoneauth.service;

import io.github.org4j.phoneauth.enums.Flow;
import io.github.org4j.phoneauth.model.Claims;
import io.github.org4j.phoneauth.model.CodeCheck;
import io.github.org4j.phoneauth.model.CodeRequest;
import io.github.org4j.phoneauth.model.Deletion;
import io.github.org4j.phoneauth.model.PasswordChange;
import io.github.org4j.phoneauth.model.Proof;
import io.github.org4j.phoneauth.model.Recovery;
import io.github.org4j.phoneauth.model.SignIn;
import io.github.org4j.phoneauth.model.SignUp;
import io.github.org4j.phoneauth.model.Step;
import io.github.org4j.phoneauth.model.Ticket;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public interface PhoneAuth {

  Instant requestCode(CodeRequest request);

  Step verify(CodeCheck check);

  void signUp(SignUp signUp);

  Ticket signIn(SignIn signIn);

  void signOut(UUID accountId, String key);

  void changePassword(PasswordChange change);

  Ticket recoverPassword(Recovery recovery);

  Ticket recoverPassword(Recovery recovery, Proof proof);

  Proof takeStep(Flow flow, String phoneNumber, String key, String stepToken);

  void changeLanguage(UUID accountId, String key, Locale language);

  List<UUID> accountIds(String phoneNumber);

  void deleteAccount(Deletion deletion);

  void withdrawConsent(UUID accountId, String key);

  Claims takeTicket(String ticket, String key);

  Claims checkRefresh(UUID accountId, UUID sessionId, String key);

  void purgeRequestIds();
}
