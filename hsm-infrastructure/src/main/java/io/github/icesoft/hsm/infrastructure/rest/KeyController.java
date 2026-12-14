package io.github.icesoft.hsm.infrastructure.rest;

import io.github.icesoft.hsm.infrastructure.config.NodeProfiles;
import org.springframework.context.annotation.Profile;
import io.github.icesoft.hsm.application.key.ExportedKey;
import io.github.icesoft.hsm.application.key.KeyManagementService;
import io.github.icesoft.hsm.application.key.KeySpecification;
import io.github.icesoft.hsm.application.port.KemTransportBlock;
import io.github.icesoft.hsm.domain.key.CheckValue;
import io.github.icesoft.hsm.domain.key.KeyAlgorithm;
import io.github.icesoft.hsm.domain.key.KeyAlias;
import io.github.icesoft.hsm.domain.key.KeyId;
import io.github.icesoft.hsm.domain.key.KeyOrigin;
import io.github.icesoft.hsm.domain.key.KeyStatus;
import io.github.icesoft.hsm.domain.key.KeyUsage;
import io.github.icesoft.hsm.domain.key.ManagedKey;
import io.github.icesoft.hsm.infrastructure.security.CurrentActor;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@Profile(NodeProfiles.CONTROL_PLANE)
@RequestMapping("/api/v1/keys")
class KeyController {

    private static final String HEX = HexValue.PATTERN;

    private final KeyManagementService keys;

    KeyController(KeyManagementService keys) {
        this.keys = keys;
    }

    @GetMapping
    @PreAuthorize(Roles.KEY_VIEWER)
    List<KeyResponse> list() {
        return keys.list().stream().map(KeyResponse::of).toList();
    }

    @GetMapping("/{id}")
    @PreAuthorize(Roles.KEY_VIEWER)
    KeyResponse get(@PathVariable UUID id) {
        return KeyResponse.of(keys.get(new KeyId(id)));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(Roles.KEY_MANAGER)
    KeyResponse generate(@Valid @RequestBody KeySpec request) {
        return KeyResponse.of(keys.generate(CurrentActor.get(), request.toSpecification()));
    }

    @PostMapping("/imports/components")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(Roles.KEY_CUSTODIAN)
    KeyResponse importComponents(@Valid @RequestBody ComponentsImport request) {
        var components = request.components().stream().map(HexValue::decodeRequired).toList();
        return KeyResponse.of(keys.importFromComponents(CurrentActor.get(), request.key().toSpecification(),
                components, checkValue(request.expectedCheckValue())));
    }

    @PostMapping("/imports/wrapped")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(Roles.KEY_MANAGER)
    KeyResponse importWrapped(@Valid @RequestBody WrappedImport request) {
        return KeyResponse.of(keys.importWrapped(CurrentActor.get(), request.key().toSpecification(),
                new KeyId(request.keyEncryptionKeyId()), HexValue.decodeRequired(request.wrappedKey()),
                checkValue(request.expectedCheckValue())));
    }

    @PostMapping("/imports/kem")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(Roles.KEY_MANAGER)
    KeyResponse importEncapsulated(@Valid @RequestBody KemImport request) {
        var block = new KemTransportBlock(HexValue.decodeRequired(request.encapsulation()),
                HexValue.decodeRequired(request.wrappedKey()));
        return KeyResponse.of(keys.importEncapsulated(CurrentActor.get(), request.key().toSpecification(),
                new KeyId(request.kemKeyId()), block, checkValue(request.expectedCheckValue())));
    }

    @PostMapping("/{id}/exports/wrapped")
    @PreAuthorize(Roles.KEY_MANAGER)
    ExportResponse exportWrapped(@PathVariable UUID id, @Valid @RequestBody WrappedExport request) {
        return ExportResponse.of(keys.exportWrapped(CurrentActor.get(), new KeyId(id), new KeyId(request.keyEncryptionKeyId())));
    }

    @PostMapping("/{id}/exports/kem")
    @PreAuthorize(Roles.KEY_MANAGER)
    ExportResponse exportEncapsulated(@PathVariable UUID id, @Valid @RequestBody KemExport request) {
        return ExportResponse.of(keys.exportEncapsulated(CurrentActor.get(), new KeyId(id),
                HexValue.decodeRequired(request.recipientPublicKey())));
    }

    @PostMapping("/{id}/suspension")
    @PreAuthorize(Roles.KEY_MANAGER)
    KeyResponse suspend(@PathVariable UUID id) {
        return KeyResponse.of(keys.suspend(CurrentActor.get(), new KeyId(id)));
    }

    @PostMapping("/{id}/reactivation")
    @PreAuthorize(Roles.KEY_MANAGER)
    KeyResponse reactivate(@PathVariable UUID id) {
        return KeyResponse.of(keys.reactivate(CurrentActor.get(), new KeyId(id)));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize(Roles.KEY_MANAGER)
    KeyResponse destroy(@PathVariable UUID id) {
        return KeyResponse.of(keys.destroy(CurrentActor.get(), new KeyId(id)));
    }

    private static CheckValue checkValue(String value) {
        return value == null || value.isBlank() ? null : new CheckValue(value);
    }

    record KeySpec(@NotBlank @Size(max = 64) String alias, @NotNull KeyAlgorithm algorithm, @NotNull KeyUsage usage) {
        KeySpecification toSpecification() {
            return new KeySpecification(new KeyAlias(alias), algorithm, usage);
        }
    }

    record ComponentsImport(@NotNull @Valid KeySpec key,
                            @NotNull @Size(min = 2, max = 9) List<@NotBlank @Pattern(regexp = HEX) String> components,
                            @Pattern(regexp = HEX) String expectedCheckValue) {
    }

    record WrappedImport(@NotNull @Valid KeySpec key, @NotNull UUID keyEncryptionKeyId,
                         @NotBlank @Pattern(regexp = HEX) String wrappedKey,
                         @Pattern(regexp = HEX) String expectedCheckValue) {
    }

    record KemImport(@NotNull @Valid KeySpec key, @NotNull UUID kemKeyId,
                     @NotBlank @Pattern(regexp = HEX) String encapsulation,
                     @NotBlank @Pattern(regexp = HEX) String wrappedKey,
                     @Pattern(regexp = HEX) String expectedCheckValue) {
    }

    record WrappedExport(@NotNull UUID keyEncryptionKeyId) {
    }

    record KemExport(@NotBlank @Pattern(regexp = HEX) String recipientPublicKey) {
    }

    record ExportResponse(String wrappedKey, String encapsulation, String checkValue) {
        static ExportResponse of(ExportedKey exported) {
            return new ExportResponse(HexValue.encode(exported.wrappedKey()), HexValue.encode(exported.encapsulation()),
                    exported.checkValue().value());
        }
    }

    record KeyResponse(UUID id, String alias, KeyAlgorithm algorithm, KeyUsage usage, KeyOrigin origin,
                       KeyStatus status, String checkValue, boolean postQuantum, String publicKey,
                       Instant createdAt, Instant updatedAt) {
        static KeyResponse of(ManagedKey key) {
            return new KeyResponse(key.id().value(), key.alias().value(), key.algorithm(), key.usage(), key.origin(),
                    key.status(), key.checkValue().value(), key.algorithm().isPostQuantum(),
                    key.publicKey().map(HexValue::encode).orElse(null), key.createdAt(), key.updatedAt());
        }
    }
}
