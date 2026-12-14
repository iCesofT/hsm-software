package io.github.icesoft.hsm.application.port;

import io.github.icesoft.hsm.application.identity.AccessToken;
import io.github.icesoft.hsm.domain.identity.User;

public interface AccessTokenIssuer {

    AccessToken issue(User user);
}
