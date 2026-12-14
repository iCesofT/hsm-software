package io.github.icesoft.hsm.infrastructure.rest;

import io.github.icesoft.hsm.infrastructure.config.NodeProfiles;
import org.springframework.context.annotation.Profile;
import io.github.icesoft.hsm.application.identity.IdentityService;
import io.github.icesoft.hsm.domain.identity.Role;
import io.github.icesoft.hsm.domain.identity.User;
import io.github.icesoft.hsm.domain.identity.UserId;
import io.github.icesoft.hsm.domain.identity.Username;
import io.github.icesoft.hsm.infrastructure.security.CurrentActor;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@RestController
@Profile(NodeProfiles.CONTROL_PLANE)
@RequestMapping("/api/v1/users")
class UserController {

    private final IdentityService identity;

    UserController(IdentityService identity) {
        this.identity = identity;
    }

    @GetMapping
    @PreAuthorize(Roles.ADMINISTRATOR)
    List<UserResponse> list() {
        return identity.list().stream().map(UserResponse::of).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(Roles.ADMINISTRATOR)
    UserResponse create(@Valid @RequestBody CreateUserRequest request) {
        return UserResponse.of(identity.create(CurrentActor.get(), new Username(request.username()),
                request.password(), request.roles()));
    }

    @PutMapping("/{id}")
    @PreAuthorize(Roles.ADMINISTRATOR)
    UserResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateUserRequest request) {
        return UserResponse.of(identity.update(CurrentActor.get(), new UserId(id), request.roles(), request.enabled()));
    }

    @PostMapping("/me/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void changePassword(@Valid @RequestBody ChangePasswordRequest request) {
        identity.changePassword(CurrentActor.get(), request.currentPassword(), request.newPassword());
    }

    record CreateUserRequest(@NotBlank @Size(max = 50) String username, @NotBlank @Size(max = 200) String password,
                             @NotEmpty Set<Role> roles) {
    }

    record UpdateUserRequest(@NotEmpty Set<Role> roles, @NotNull Boolean enabled) {
    }

    record ChangePasswordRequest(@NotBlank String currentPassword, @NotBlank @Size(max = 200) String newPassword) {
    }

    record UserResponse(UUID id, String username, Set<Role> roles, boolean enabled, Instant createdAt) {
        static UserResponse of(User user) {
            return new UserResponse(user.id().value(), user.username().value(), user.roles(), user.enabled(),
                    user.createdAt());
        }
    }
}
