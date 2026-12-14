package io.github.icesoft.hsm.infrastructure.cluster;

import io.github.icesoft.hsm.application.cluster.MasterKeyReplication;
import io.github.icesoft.hsm.domain.shared.Hex;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@ConditionalOnProperty(prefix = "hsm.cluster.replication", name = "enabled", havingValue = "true")
class MasterKeyTransferController {

    private final MasterKeyReplication replication;

    MasterKeyTransferController(MasterKeyReplication replication) {
        this.replication = replication;
    }

    @PostMapping(MasterKeyTransfer.PATH)
    MasterKeyTransfer.Response transfer(@Valid @RequestBody MasterKeyTransfer.Request request,
                                        HttpServletRequest connection) {
        var delivery = replication.deliver(request.credential(), connection.getRemoteAddr(),
                Hex.decode(request.publicKey()));
        return new MasterKeyTransfer.Response(Hex.encode(delivery.block().encapsulation()),
                Hex.encode(delivery.block().wrappedKey()), delivery.sealEpoch());
    }
}
