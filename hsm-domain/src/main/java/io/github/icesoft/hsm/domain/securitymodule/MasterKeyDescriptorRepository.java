package io.github.icesoft.hsm.domain.securitymodule;

import java.util.Optional;

public interface MasterKeyDescriptorRepository {

    Optional<MasterKeyDescriptor> find();

    void save(MasterKeyDescriptor descriptor);
}
