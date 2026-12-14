package io.github.icesoft.hsm.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

interface MasterKeyDescriptorJpaRepository extends JpaRepository<MasterKeyDescriptorEntity, Short> {
}
