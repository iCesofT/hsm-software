package io.github.icesoft.hsm.application.identity;

import io.github.icesoft.hsm.application.audit.AuditTrail;
import io.github.icesoft.hsm.application.port.AccessTokenIssuer;
import io.github.icesoft.hsm.application.port.PasswordHasher;
import io.github.icesoft.hsm.application.port.UnitOfWork;
import io.github.icesoft.hsm.application.shared.Actor;
import io.github.icesoft.hsm.domain.audit.AuditAction;
import io.github.icesoft.hsm.domain.audit.AuditRecord;
import io.github.icesoft.hsm.domain.identity.PasswordPolicy;
import io.github.icesoft.hsm.domain.identity.Role;
import io.github.icesoft.hsm.domain.identity.User;
import io.github.icesoft.hsm.domain.identity.UserId;
import io.github.icesoft.hsm.domain.identity.UserRepository;
import io.github.icesoft.hsm.domain.identity.Username;
import io.github.icesoft.hsm.domain.shared.ConflictException;
import io.github.icesoft.hsm.domain.shared.DomainException;
import io.github.icesoft.hsm.domain.shared.NotFoundException;

import java.time.Clock;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

public class IdentityService {

    private final UserRepository users;
    private final PasswordHasher passwordHasher;
    private final AccessTokenIssuer tokenIssuer;
    private final AuditTrail auditTrail;
    private final UnitOfWork unitOfWork;
    private final Clock clock;
    private final String unknownUserHash;

    public IdentityService(UserRepository users, PasswordHasher passwordHasher, AccessTokenIssuer tokenIssuer,
                           AuditTrail auditTrail, UnitOfWork unitOfWork, Clock clock) {
        this.users = users;
        this.passwordHasher = passwordHasher;
        this.tokenIssuer = tokenIssuer;
        this.auditTrail = auditTrail;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
        this.unknownUserHash = passwordHasher.hash("unknown-user-timing-guard-0");
    }

    public AccessToken authenticate(String username, String password) {
        var user = unitOfWork.inTransaction(() -> findActive(username));
        var hash = user == null ? unknownUserHash : user.passwordHash();
        boolean valid = passwordHasher.matches(password, hash) && user != null;
        var actor = user == null ? String.valueOf(username) : user.username().value();
        if (!valid) {
            auditTrail.append(AuditRecord.failure(actor, AuditAction.USER_AUTHENTICATED, actor, "Invalid credentials"));
            throw new AuthenticationFailedException();
        }
        auditTrail.append(AuditRecord.success(actor, AuditAction.USER_AUTHENTICATED, actor, ""));
        return tokenIssuer.issue(user);
    }

    private User findActive(String username) {
        try {
            return users.findByUsername(new Username(username)).filter(User::enabled).orElse(null);
        } catch (DomainException e) {
            return null;
        }
    }

    public List<User> list() {
        return unitOfWork.inTransaction(users::findAll);
    }

    public User create(Actor actor, Username username, String password, Set<Role> roles) {
        return auditTrail.audited(actor, AuditAction.USER_CREATED, username.value(), () -> {
            if (users.findByUsername(username).isPresent()) {
                throw new ConflictException("User " + username + " already exists");
            }
            PasswordPolicy.validate(password);
            return users.save(User.register(username, passwordHasher.hash(password), roles, clock.instant()));
        });
    }

    public User update(Actor actor, UserId id, Set<Role> roles, boolean enabled) {
        return auditTrail.audited(actor, AuditAction.USER_UPDATED, id.toString(), () -> {
            var user = users.findById(id).orElseThrow(() -> new NotFoundException("User " + id + " not found"));
            if (user.username().value().equals(actor.name()) && (!enabled || !roles.contains(Role.ADMINISTRATOR))) {
                throw new DomainException("Administrators cannot disable themselves or remove their own administrator role");
            }
            user.assignRoles(roles);
            if (enabled) {
                user.enable();
            } else {
                user.disable();
            }
            return users.save(user);
        });
    }

    public void changePassword(Actor actor, String currentPassword, String newPassword) {
        auditTrail.audited(actor, AuditAction.USER_PASSWORD_CHANGED, actor.name(), () -> {
            var user = users.findByUsername(new Username(actor.name()))
                    .orElseThrow(() -> new NotFoundException("User " + actor.name() + " not found"));
            if (!passwordHasher.matches(currentPassword, user.passwordHash())) {
                throw new AuthenticationFailedException();
            }
            PasswordPolicy.validate(newPassword);
            user.changePassword(passwordHasher.hash(newPassword));
            users.save(user);
        });
    }

    public void ensureInitialAdministrator(Username username, String password, Set<Role> roles) {
        boolean noUsers = unitOfWork.inTransaction(() -> users.count() == 0);
        if (noUsers) {
            var allRoles = EnumSet.copyOf(roles.isEmpty() ? Set.of(Role.ADMINISTRATOR) : roles);
            allRoles.add(Role.ADMINISTRATOR);
            create(Actor.SYSTEM, username, password, allRoles);
        }
    }
}
