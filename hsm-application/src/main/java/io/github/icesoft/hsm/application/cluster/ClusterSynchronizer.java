package io.github.icesoft.hsm.application.cluster;

import io.github.icesoft.hsm.application.key.KeyVault;
import io.github.icesoft.hsm.application.port.ClusterSignals;
import io.github.icesoft.hsm.application.securitymodule.SecurityModuleService;

public class ClusterSynchronizer {

    private final ClusterSignals signals;
    private final KeyVault vault;
    private final SecurityModuleService securityModule;
    private long keysEpoch = Long.MIN_VALUE;

    public ClusterSynchronizer(ClusterSignals signals, KeyVault vault, SecurityModuleService securityModule) {
        this.signals = signals;
        this.vault = vault;
        this.securityModule = securityModule;
    }

    public synchronized void synchronize() {
        var epoch = signals.current();
        if (epoch.keys() != keysEpoch) {
            vault.forgetKeys();
            keysEpoch = epoch.keys();
        }
        securityModule.followClusterSeal(epoch.seal());
        securityModule.adoptEstablishedMasterKey();
    }
}
