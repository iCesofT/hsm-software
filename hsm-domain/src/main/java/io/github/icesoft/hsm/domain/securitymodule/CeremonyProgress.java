package io.github.icesoft.hsm.domain.securitymodule;

import java.util.Set;

public record CeremonyProgress(int componentsRequired, Set<String> custodians) {

    public int componentsSubmitted() {
        return custodians.size();
    }
}
