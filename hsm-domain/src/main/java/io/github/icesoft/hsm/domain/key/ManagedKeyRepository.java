package io.github.icesoft.hsm.domain.key;

import java.util.List;
import java.util.Optional;

public interface ManagedKeyRepository {

    ManagedKey save(ManagedKey key);

    Optional<ManagedKey> findById(KeyId id);

    boolean existsByAlias(KeyAlias alias);

    List<ManagedKey> findAll();
}
