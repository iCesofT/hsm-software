package io.github.icesoft.hsm.domain.identity;

import java.util.List;
import java.util.Optional;

public interface UserRepository {

    User save(User user);

    Optional<User> findById(UserId id);

    Optional<User> findByUsername(Username username);

    List<User> findAll();

    long count();
}
