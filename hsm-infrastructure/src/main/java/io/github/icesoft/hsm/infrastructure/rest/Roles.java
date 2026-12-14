package io.github.icesoft.hsm.infrastructure.rest;

final class Roles {

    static final String ADMINISTRATOR = "hasRole('ADMINISTRATOR')";
    static final String KEY_CUSTODIAN = "hasRole('KEY_CUSTODIAN')";
    static final String KEY_MANAGER = "hasRole('KEY_MANAGER')";
    static final String CRYPTO_OPERATOR = "hasRole('CRYPTO_OPERATOR')";
    static final String AUDITOR = "hasRole('AUDITOR')";
    static final String KEY_VIEWER = "hasAnyRole('ADMINISTRATOR','KEY_MANAGER','CRYPTO_OPERATOR','AUDITOR')";

    private Roles() {
    }
}
