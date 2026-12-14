package io.github.icesoft.hsm.domain.securitymodule;

import io.github.icesoft.hsm.domain.shared.Bytes;
import io.github.icesoft.hsm.domain.shared.DomainException;

import java.time.Instant;
import java.util.Optional;

public final class SecurityModule {

    public static final int MASTER_KEY_LENGTH = 32;
    public static final int MIN_COMPONENTS = 2;
    public static final int MAX_COMPONENTS = 9;

    private MasterKeyDescriptor descriptor;
    private ComponentCeremony ceremony;
    private volatile byte[] masterKey;

    public SecurityModule(MasterKeyDescriptor descriptor) {
        this.descriptor = descriptor;
    }

    public SecurityModuleState state() {
        if (descriptor == null) {
            return SecurityModuleState.UNINITIALIZED;
        }
        return masterKey == null ? SecurityModuleState.SEALED : SecurityModuleState.OPERATIONAL;
    }

    public void beginInitialization(int componentsRequired) {
        if (state() != SecurityModuleState.UNINITIALIZED) {
            throw new DomainException("Security module already has a master key");
        }
        if (ceremony != null) {
            throw new DomainException("A master key ceremony is already in progress");
        }
        if (componentsRequired < MIN_COMPONENTS || componentsRequired > MAX_COMPONENTS) {
            throw new DomainException("Components required must be between " + MIN_COMPONENTS + " and " + MAX_COMPONENTS);
        }
        ceremony = new ComponentCeremony(componentsRequired);
    }

    public Optional<MasterKeyDescriptor> submitComponent(String custodian, byte[] component, MasterKeyCheck check,
                                                         Instant now) {
        switch (state()) {
            case OPERATIONAL -> throw new DomainException("Security module is already operational");
            case UNINITIALIZED -> {
                if (ceremony == null) {
                    throw new DomainException("Master key initialization has not been started");
                }
            }
            case SEALED -> {
                if (ceremony == null) {
                    ceremony = new ComponentCeremony(descriptor.componentsRequired());
                }
            }
        }
        ceremony.submit(custodian, component);
        if (!ceremony.isComplete()) {
            return Optional.empty();
        }
        return complete(check, now);
    }

    private Optional<MasterKeyDescriptor> complete(MasterKeyCheck check, Instant now) {
        var candidate = ceremony.combine();
        int required = ceremony.componentsRequired();
        abortCeremony();
        var checkValue = check.of(candidate);
        if (descriptor == null) {
            descriptor = new MasterKeyDescriptor(checkValue, required, now);
            masterKey = candidate;
            return Optional.of(descriptor);
        }
        if (!descriptor.checkValue().matches(checkValue)) {
            Bytes.wipe(candidate);
            throw new DomainException("Combined components do not match the master key check value " + descriptor.checkValue());
        }
        masterKey = candidate;
        return Optional.empty();
    }

    public void unseal(byte[] candidate, MasterKeyCheck check) {
        if (state() != SecurityModuleState.SEALED) {
            throw new DomainException("Security module is " + state() + "; only a sealed module accepts a replicated master key");
        }
        if (!descriptor.checkValue().matches(check.of(candidate))) {
            throw new DomainException("Replicated master key does not match the check value " + descriptor.checkValue());
        }
        abortCeremony();
        masterKey = candidate.clone();
    }

    public void abortCeremony() {
        if (ceremony != null) {
            ceremony.wipe();
            ceremony = null;
        }
    }

    public void seal() {
        abortCeremony();
        var withdrawn = masterKey;
        masterKey = null;
        Bytes.wipe(withdrawn);
    }

    public byte[] masterKey() {
        var current = masterKey;
        if (current == null) {
            throw new SecurityModuleUnavailableException(state());
        }
        var copy = current.clone();
        if (masterKey != current) {
            Bytes.wipe(copy);
            throw new SecurityModuleUnavailableException(SecurityModuleState.SEALED);
        }
        return copy;
    }

    public Optional<MasterKeyDescriptor> descriptor() {
        return Optional.ofNullable(descriptor);
    }

    public Optional<CeremonyProgress> ceremonyProgress() {
        return Optional.ofNullable(ceremony)
                .map(c -> new CeremonyProgress(c.componentsRequired(), c.custodians()));
    }
}
