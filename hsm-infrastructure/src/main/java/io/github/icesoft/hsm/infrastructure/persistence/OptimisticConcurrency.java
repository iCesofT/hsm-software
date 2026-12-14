package io.github.icesoft.hsm.infrastructure.persistence;

import io.github.icesoft.hsm.domain.shared.ConflictException;

final class OptimisticConcurrency {

    private OptimisticConcurrency() {
    }

    static void requireVersion(Long stored, long expected, String what) {
        if (stored != null && stored != expected) {
            throw new ConflictException(what + " was modified concurrently; reload and retry");
        }
    }
}
