package com.papermarkets.user;

import com.papermarkets.account.Account;
import com.papermarkets.account.AccountKind;
import com.papermarkets.account.AccountRepository;
import com.papermarkets.account.LedgerService;
import com.papermarkets.common.ApiException;
import com.papermarkets.user.dto.LoginRequest;
import com.papermarkets.user.dto.MeResponse;
import com.papermarkets.user.dto.SignupRequest;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class UserService {

  /** BCrypt ignores everything after 72 bytes, so longer passwords are refused, not cut. */
  private static final int BCRYPT_MAX_BYTES = 72;

  private final UserRepository users;
  private final AccountRepository accounts;
  private final LedgerService ledger;
  private final PasswordEncoder encoder;
  private final TransactionTemplate transactions;
  private final Clock clock;
  private final String decoyHash;

  UserService(
      UserRepository users,
      AccountRepository accounts,
      LedgerService ledger,
      PasswordEncoder encoder,
      TransactionTemplate transactions,
      Clock clock) {
    this.users = users;
    this.accounts = accounts;
    this.ledger = ledger;
    this.encoder = encoder;
    this.transactions = transactions;
    this.clock = clock;
    this.decoyHash = encoder.encode("no user has this password");
  }

  /** Creates the user, both accounts and the starting credits together, or nothing at all. */
  public CurrentUser signUp(SignupRequest request) {
    String password = request.password();
    if (password.getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_BYTES) {
      throw ApiException.badRequest("PASSWORD_TOO_LONG", "Use a shorter password.");
    }
    if (password.toLowerCase().contains(request.username().toLowerCase())) {
      throw ApiException.badRequest(
          "PASSWORD_TOO_WEAK", "Your password must not contain your username.");
    }
    // Hashing is slow on purpose. Doing it first keeps the transaction short.
    String hash = encoder.encode(password);
    try {
      return transactions.execute(status -> {
        User user =
            users.saveAndFlush(
                new User(UserKind.PERSON, request.username(), hash, clock.instant()));
        ledger.openAccounts(user.getId(), clock.instant());
        return new CurrentUser(user.getId(), user.getUsername());
      });
    } catch (DataIntegrityViolationException e) {
      throw ApiException.conflict("USERNAME_TAKEN", "That username is taken.");
    }
  }

  /**
   * Creates a bot or a demo account, which nobody can log in to. Runs in the caller's transaction.
   *
   * @param startedAt when the starting credits were given
   */
  @Transactional(propagation = Propagation.MANDATORY)
  public CurrentUser createWithoutPassword(UserKind kind, String username, Instant startedAt) {
    User user = users.saveAndFlush(new User(kind, username, null, clock.instant()));
    ledger.openAccounts(user.getId(), startedAt);
    return new CurrentUser(user.getId(), username);
  }

  /** Answers the same way, and just as slowly, whether the username or the password is wrong. */
  public CurrentUser authenticate(LoginRequest request) {
    Optional<User> user =
        users.findByUsername(request.username()).filter(u -> u.getKind() == UserKind.PERSON);
    String hash = user.map(User::getPasswordHash).orElse(decoyHash);
    boolean matches = encoder.matches(request.password(), hash);
    if (user.isEmpty() || !matches) {
      throw new ApiException(
          HttpStatus.UNAUTHORIZED, "BAD_CREDENTIALS", "The username or password is wrong.");
    }
    return new CurrentUser(user.get().getId(), user.get().getUsername());
  }

  public MeResponse me(CurrentUser user) {
    return new MeResponse(
        user.username(),
        account(user, AccountKind.MAIN).getBalance(),
        account(user, AccountKind.PRACTICE).available(),
        users.findById(user.id()).orElseThrow().getKind() == UserKind.DEMO);
  }

  private Account account(CurrentUser user, AccountKind kind) {
    return accounts.findByUserIdAndKind(user.id(), kind).orElseThrow();
  }
}
