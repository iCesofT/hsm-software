package io.github.icesoft.hsm.application.port;

import io.github.icesoft.hsm.domain.key.CheckValue;
import io.github.icesoft.hsm.domain.key.KeyBinding;
import io.github.icesoft.hsm.domain.key.ProtectedKeyMaterial;

public interface KeyMaterialProtection {

    ProtectedKeyMaterial protect(byte[] masterKey, KeyBinding binding, byte[] clearMaterial);

    byte[] unprotect(byte[] masterKey, KeyBinding binding, ProtectedKeyMaterial material);

    CheckValue masterKeyCheckValue(byte[] masterKey);
}
