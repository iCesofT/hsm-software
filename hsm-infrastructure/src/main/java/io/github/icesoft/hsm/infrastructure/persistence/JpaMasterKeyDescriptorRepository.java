package io.github.icesoft.hsm.infrastructure.persistence;

import io.github.icesoft.hsm.domain.key.CheckValue;
import io.github.icesoft.hsm.domain.securitymodule.MasterKeyDescriptor;
import io.github.icesoft.hsm.domain.securitymodule.MasterKeyDescriptorRepository;
import io.github.icesoft.hsm.domain.shared.ConflictException;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
class JpaMasterKeyDescriptorRepository implements MasterKeyDescriptorRepository {

    private final MasterKeyDescriptorJpaRepository jpa;

    JpaMasterKeyDescriptorRepository(MasterKeyDescriptorJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Optional<MasterKeyDescriptor> find() {
        return jpa.findById(MasterKeyDescriptorEntity.SINGLETON_ID)
                .map(e -> new MasterKeyDescriptor(new CheckValue(e.checkValue), e.componentsRequired, e.establishedAt));
    }

    @Override
    public void save(MasterKeyDescriptor descriptor) {
        if (jpa.existsById(MasterKeyDescriptorEntity.SINGLETON_ID)) {
            throw new ConflictException("A master key is already established");
        }
        var entity = new MasterKeyDescriptorEntity();
        entity.id = MasterKeyDescriptorEntity.SINGLETON_ID;
        entity.checkValue = descriptor.checkValue().value();
        entity.componentsRequired = descriptor.componentsRequired();
        entity.establishedAt = descriptor.establishedAt();
        jpa.saveAndFlush(entity);
    }
}
