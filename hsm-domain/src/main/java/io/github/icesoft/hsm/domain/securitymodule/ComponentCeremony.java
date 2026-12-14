package io.github.icesoft.hsm.domain.securitymodule;

import io.github.icesoft.hsm.domain.shared.Bytes;
import io.github.icesoft.hsm.domain.shared.DomainException;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

final class ComponentCeremony {

    private final int componentsRequired;
    private final Map<String, byte[]> components = new LinkedHashMap<>();

    ComponentCeremony(int componentsRequired) {
        this.componentsRequired = componentsRequired;
    }

    void submit(String custodian, byte[] component) {
        if (component.length != SecurityModule.MASTER_KEY_LENGTH) {
            throw new DomainException("Master key component must be " + SecurityModule.MASTER_KEY_LENGTH + " bytes");
        }
        if (components.containsKey(custodian)) {
            throw new DomainException("Custodian " + custodian + " already submitted a component; dual control requires a different custodian");
        }
        components.put(custodian, component.clone());
    }

    boolean isComplete() {
        return components.size() >= componentsRequired;
    }

    byte[] combine() {
        var combined = new byte[SecurityModule.MASTER_KEY_LENGTH];
        for (byte[] component : components.values()) {
            var next = Bytes.xor(combined, component);
            Bytes.wipe(combined);
            combined = next;
        }
        return combined;
    }

    void wipe() {
        components.values().forEach(Bytes::wipe);
        components.clear();
    }

    int componentsRequired() {
        return componentsRequired;
    }

    Set<String> custodians() {
        return Set.copyOf(components.keySet());
    }
}
