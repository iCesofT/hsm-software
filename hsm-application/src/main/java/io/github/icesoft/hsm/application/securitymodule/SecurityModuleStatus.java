package io.github.icesoft.hsm.application.securitymodule;

import io.github.icesoft.hsm.domain.securitymodule.CeremonyProgress;
import io.github.icesoft.hsm.domain.securitymodule.MasterKeyDescriptor;
import io.github.icesoft.hsm.domain.securitymodule.SecurityModuleState;

import java.util.Optional;

public record SecurityModuleStatus(SecurityModuleState state,
                                   Optional<MasterKeyDescriptor> masterKey,
                                   Optional<CeremonyProgress> ceremony) {
}
