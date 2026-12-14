package io.github.icesoft.hsm.infrastructure.persistence;

import io.github.icesoft.hsm.application.port.ClusterEpoch;
import io.github.icesoft.hsm.application.port.ClusterSignals;
import org.springframework.stereotype.Repository;

@Repository
class JpaClusterSignals implements ClusterSignals {

    private final ClusterEpochJpaRepository jpa;

    JpaClusterSignals(ClusterEpochJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public ClusterEpoch current() {
        return jpa.findById(ClusterEpochEntity.SINGLETON_ID)
                .map(e -> new ClusterEpoch(e.keysEpoch, e.sealEpoch))
                .orElseThrow(() -> new IllegalStateException("Cluster epoch row is missing"));
    }

    @Override
    public void keysChanged() {
        requireUpdated(jpa.incrementKeysEpoch(ClusterEpochEntity.SINGLETON_ID));
    }

    @Override
    public void sealed() {
        requireUpdated(jpa.incrementSealEpoch(ClusterEpochEntity.SINGLETON_ID));
    }

    private static void requireUpdated(int rows) {
        if (rows != 1) {
            throw new IllegalStateException("Cluster epoch row is missing");
        }
    }
}
