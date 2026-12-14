package io.github.icesoft.hsm.infrastructure.cluster;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public final class MasterKeyTransfer {

    public static final String PATH = "/internal/v1/master-key/transfers";

    private MasterKeyTransfer() {
    }

    record Request(@NotBlank String credential,
                   @NotBlank @Pattern(regexp = "^([0-9A-Fa-f]{2})+$") String publicKey) {
    }

    record Response(String encapsulation, String wrappedKey, long sealEpoch) {
    }
}
