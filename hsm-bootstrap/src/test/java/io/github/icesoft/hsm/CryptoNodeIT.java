package io.github.icesoft.hsm;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "hsm.security.jwt-secret=integration-test-secret-with-at-least-32-bytes",
        "hsm.bootstrap.admin-username=admin",
        "hsm.bootstrap.admin-password=" + NodeProfileSupport.ADMIN_PASSWORD,
        "hsm.bootstrap.admin-roles=ADMINISTRATOR,KEY_CUSTODIAN,KEY_MANAGER,CRYPTO_OPERATOR,AUDITOR"
})
@ActiveProfiles("crypto")
@AutoConfigureMockMvc
@ImportTestcontainers(SharedPostgres.class)
class CryptoNodeIT {

    @Autowired
    MockMvc mvc;

    @Test
    void servesCryptographicOperationsAndUnsealingButNotManagement() throws Exception {
        var token = NodeProfileSupport.adminToken(mvc);

        NodeProfileSupport.call(mvc, token, post("/api/v1/crypto/encrypt")).andExpect(status().isBadRequest());
        NodeProfileSupport.call(mvc, token, get("/api/v1/security-module")).andExpect(status().isOk());
        NodeProfileSupport.call(mvc, token, post("/api/v1/security-module/components")).andExpect(status().isBadRequest());
        NodeProfileSupport.call(mvc, token, post("/api/v1/security-module/initialization")).andExpect(status().isNotFound());
        NodeProfileSupport.call(mvc, token, post("/api/v1/security-module/seal")).andExpect(status().isNotFound());
        NodeProfileSupport.call(mvc, token, get("/api/v1/keys")).andExpect(status().isNotFound());
        NodeProfileSupport.call(mvc, token, get("/api/v1/users")).andExpect(status().isNotFound());
        NodeProfileSupport.call(mvc, token, get("/api/v1/audit-events")).andExpect(status().isNotFound());
    }
}
