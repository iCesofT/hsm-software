package io.github.icesoft.hsm.infrastructure.persistence;

import io.github.icesoft.hsm.domain.identity.User;
import io.github.icesoft.hsm.domain.identity.UserId;
import io.github.icesoft.hsm.domain.identity.UserRepository;
import io.github.icesoft.hsm.domain.identity.Username;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
class JpaUserRepository implements UserRepository {

    private final UserJpaRepository jpa;

    JpaUserRepository(UserJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public User save(User user) {
        var entity = jpa.findById(user.id().value()).orElseGet(UserEntity::new);
        OptimisticConcurrency.requireVersion(entity.version, user.version(), "User " + user.username());
        entity.id = user.id().value();
        entity.username = user.username().value();
        entity.passwordHash = user.passwordHash();
        entity.enabled = user.enabled();
        entity.roles.clear();
        entity.roles.addAll(user.roles());
        entity.createdAt = user.createdAt();
        return toDomain(jpa.saveAndFlush(entity));
    }

    @Override
    public Optional<User> findById(UserId id) {
        return jpa.findById(id.value()).map(JpaUserRepository::toDomain);
    }

    @Override
    public Optional<User> findByUsername(Username username) {
        return jpa.findByUsername(username.value()).map(JpaUserRepository::toDomain);
    }

    @Override
    public List<User> findAll() {
        return jpa.findAllByOrderByUsernameAsc().stream().map(JpaUserRepository::toDomain).toList();
    }

    @Override
    public long count() {
        return jpa.count();
    }

    private static User toDomain(UserEntity e) {
        return User.restore(new UserId(e.id), new Username(e.username), e.passwordHash, e.roles, e.enabled,
                e.createdAt, e.version);
    }
}
