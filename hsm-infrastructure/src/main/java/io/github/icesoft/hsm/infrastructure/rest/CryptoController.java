package io.github.icesoft.hsm.infrastructure.rest;

import io.github.icesoft.hsm.infrastructure.config.NodeProfiles;
import org.springframework.context.annotation.Profile;
import io.github.icesoft.hsm.application.crypto.CryptoOperationService;
import io.github.icesoft.hsm.domain.key.KeyId;
import io.github.icesoft.hsm.domain.payment.CipherMode;
import io.github.icesoft.hsm.domain.payment.MacAlgorithm;
import io.github.icesoft.hsm.domain.payment.MacPadding;
import io.github.icesoft.hsm.domain.payment.Pan;
import io.github.icesoft.hsm.domain.payment.Pin;
import io.github.icesoft.hsm.domain.payment.PinBlockFormat;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@Profile(NodeProfiles.DATA_PLANE)
@RequestMapping("/api/v1/crypto")
@PreAuthorize(Roles.CRYPTO_OPERATOR)
class CryptoController {

    private static final String HEX = HexValue.PATTERN;
    private static final int MAX_DATA_HEX = 2 * 1024 * 1024;

    private final CryptoOperationService crypto;

    CryptoController(CryptoOperationService crypto) {
        this.crypto = crypto;
    }

    @PostMapping("/encrypt")
    CipherResponse encrypt(@Valid @RequestBody CipherRequest request) {
        var result = crypto.encrypt(new KeyId(request.keyId()), request.mode(), HexValue.decode(request.iv()),
                HexValue.decode(request.aad()), HexValue.decodeRequired(request.data()));
        return new CipherResponse(HexValue.encode(result.data()), HexValue.encode(result.iv()));
    }

    @PostMapping("/decrypt")
    CipherResponse decrypt(@Valid @RequestBody CipherRequest request) {
        var data = crypto.decrypt(new KeyId(request.keyId()), request.mode(), HexValue.decode(request.iv()),
                HexValue.decode(request.aad()), HexValue.decodeRequired(request.data()));
        return new CipherResponse(HexValue.encode(data), request.iv());
    }

    @PostMapping("/mac")
    MacResponse generateMac(@Valid @RequestBody MacRequest request) {
        var mac = crypto.generateMac(new KeyId(request.keyId()), request.algorithm(), request.padding(),
                HexValue.decodeRequired(request.data()));
        return new MacResponse(HexValue.encode(mac));
    }

    @PostMapping("/mac/verification")
    VerificationResponse verifyMac(@Valid @RequestBody MacVerificationRequest request) {
        return new VerificationResponse(crypto.verifyMac(new KeyId(request.keyId()), request.algorithm(),
                request.padding(), HexValue.decodeRequired(request.data()), HexValue.decodeRequired(request.mac())));
    }

    @PostMapping("/pin-blocks")
    PinBlockResponse encryptPin(@Valid @RequestBody PinEncryptionRequest request) {
        var pinBlock = crypto.encryptPin(new KeyId(request.keyId()), request.format(), new Pin(request.pin()), pan(request.pan()));
        return new PinBlockResponse(HexValue.encode(pinBlock), request.format());
    }

    @PostMapping("/pin-blocks/translation")
    PinBlockResponse translatePin(@Valid @RequestBody PinTranslationRequest request) {
        var pinBlock = crypto.translatePin(new KeyId(request.sourceKeyId()), request.sourceFormat(),
                new KeyId(request.destinationKeyId()), request.destinationFormat(),
                HexValue.decodeRequired(request.pinBlock()), pan(request.pan()));
        return new PinBlockResponse(HexValue.encode(pinBlock), request.destinationFormat());
    }

    @PostMapping("/signatures")
    SignatureResponse sign(@Valid @RequestBody SignRequest request) {
        return new SignatureResponse(HexValue.encode(crypto.sign(new KeyId(request.keyId()),
                HexValue.decodeRequired(request.data()))));
    }

    @PostMapping("/signatures/verification")
    VerificationResponse verify(@Valid @RequestBody SignatureVerificationRequest request) {
        return new VerificationResponse(crypto.verifySignature(new KeyId(request.keyId()),
                HexValue.decodeRequired(request.data()), HexValue.decodeRequired(request.signature())));
    }

    private static Pan pan(String value) {
        return value == null || value.isBlank() ? null : new Pan(value);
    }

    record CipherRequest(@NotNull UUID keyId, @NotNull CipherMode mode,
                         @NotNull @Size(max = MAX_DATA_HEX) @Pattern(regexp = HEX) String data,
                         @Pattern(regexp = HEX) String iv, @Pattern(regexp = HEX) String aad) {
    }

    record CipherResponse(String data, String iv) {
    }

    record MacRequest(@NotNull UUID keyId, @NotNull MacAlgorithm algorithm, MacPadding padding,
                      @NotNull @Size(max = MAX_DATA_HEX) @Pattern(regexp = HEX) String data) {
    }

    record MacVerificationRequest(@NotNull UUID keyId, @NotNull MacAlgorithm algorithm, MacPadding padding,
                                  @NotNull @Size(max = MAX_DATA_HEX) @Pattern(regexp = HEX) String data,
                                  @NotBlank @Pattern(regexp = HEX) String mac) {
    }

    record MacResponse(String mac) {
    }

    record VerificationResponse(boolean valid) {
    }

    record PinEncryptionRequest(@NotNull UUID keyId, @NotNull PinBlockFormat format,
                                @NotBlank @Pattern(regexp = "\\d{4,12}") String pin,
                                @Pattern(regexp = "\\d{12,19}") String pan) {
    }

    record PinTranslationRequest(@NotNull UUID sourceKeyId, @NotNull PinBlockFormat sourceFormat,
                                 @NotNull UUID destinationKeyId, @NotNull PinBlockFormat destinationFormat,
                                 @NotBlank @Pattern(regexp = HEX) String pinBlock,
                                 @Pattern(regexp = "\\d{12,19}") String pan) {
    }

    record PinBlockResponse(String pinBlock, PinBlockFormat format) {
    }

    record SignRequest(@NotNull UUID keyId, @NotNull @Size(max = MAX_DATA_HEX) @Pattern(regexp = HEX) String data) {
    }

    record SignatureVerificationRequest(@NotNull UUID keyId,
                                        @NotNull @Size(max = MAX_DATA_HEX) @Pattern(regexp = HEX) String data,
                                        @NotBlank @Pattern(regexp = HEX) String signature) {
    }

    record SignatureResponse(String signature) {
    }
}
