package io.github.icesoft.hsm.application.securitymodule;

import io.github.icesoft.hsm.domain.key.CheckValue;

public record KeyComponent(byte[] value, CheckValue checkValue) {
}
