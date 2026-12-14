package io.github.icesoft.hsm.domain.securitymodule;

import io.github.icesoft.hsm.domain.key.CheckValue;

@FunctionalInterface
public interface MasterKeyCheck {

    CheckValue of(byte[] masterKey);
}
