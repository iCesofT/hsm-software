package io.github.icesoft.hsm.infrastructure.security;

import io.github.icesoft.hsm.application.identity.AccessToken;
import io.github.icesoft.hsm.application.port.AccessTokenIssuer;
import io.github.icesoft.hsm.domain.identity.Role;
import io.github.icesoft.hsm.domain.identity.User;
import io.github.icesoft.hsm.infrastructure.config.HsmProperties;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.UUID;

@Component
class JwtAccessTokenIssuer implements AccessTokenIssuer {

    static final String ROLES_CLAIM = "roles";

    private final JwtEncoder encoder;
    private final HsmProperties properties;
    private final Clock clock;

    JwtAccessTokenIssuer(JwtEncoder encoder, HsmProperties properties, Clock clock) {
        this.encoder = encoder;
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    public AccessToken issue(User user) {
        var now = clock.instant();
        var expiresAt = now.plus(properties.security().tokenTtl());
        var claims = JwtClaimsSet.builder()
                .id(UUID.randomUUID().toString())
                .issuer(properties.security().issuer())
                .subject(user.username().value())
                .issuedAt(now)
                .expiresAt(expiresAt)
                .claim(ROLES_CLAIM, user.roles().stream().map(Role::name).toList())
                .build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        var token = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new AccessToken(token, expiresAt, user.username().value(), user.roles());
    }
}
