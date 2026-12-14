package io.github.icesoft.hsm.infrastructure.rest;

import io.github.icesoft.hsm.application.identity.AccessToken;
import io.github.icesoft.hsm.application.identity.IdentityService;
import io.github.icesoft.hsm.domain.identity.Role;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Set;

@RestController
@RequestMapping("/api/v1/auth")
class AuthController {

    private final IdentityService identity;

    AuthController(IdentityService identity) {
        this.identity = identity;
    }

    @PostMapping("/token")
    TokenResponse token(@Valid @RequestBody TokenRequest request) {
        return TokenResponse.of(identity.authenticate(request.username(), request.password()));
    }

    record TokenRequest(@NotBlank @Size(max = 50) String username, @NotBlank @Size(max = 200) String password) {
    }

    record TokenResponse(String accessToken, String tokenType, Instant expiresAt, String username, Set<Role> roles) {
        static TokenResponse of(AccessToken token) {
            return new TokenResponse(token.value(), "Bearer", token.expiresAt(), token.username(), token.roles());
        }
    }
}
