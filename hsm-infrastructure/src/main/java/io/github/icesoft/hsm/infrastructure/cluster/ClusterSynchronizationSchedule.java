package io.github.icesoft.hsm.infrastructure.cluster;

import io.github.icesoft.hsm.application.cluster.ClusterSynchronizer;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
class ClusterSynchronizationSchedule {

    private final ClusterSynchronizer synchronizer;

    ClusterSynchronizationSchedule(ClusterSynchronizer synchronizer) {
        this.synchronizer = synchronizer;
    }

    @Scheduled(fixedDelayString = "${hsm.cluster.sync-interval:PT1S}")
    void synchronize() {
        synchronizer.synchronize();
    }
}
