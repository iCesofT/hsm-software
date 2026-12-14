package io.github.icesoft.hsm;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "hsm.security.jwt-secret=integration-test-secret-with-at-least-32-bytes",
        "hsm.bootstrap.admin-username=admin",
        "hsm.bootstrap.admin-password=Admin-Password-2026",
        "hsm.bootstrap.admin-roles=ADMINISTRATOR,KEY_CUSTODIAN,KEY_MANAGER,CRYPTO_OPERATOR,AUDITOR"
})
@AutoConfigureMockMvc
@ImportTestcontainers(SharedPostgres.class)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class HsmApplicationIT {

    @Autowired
    MockMvc mvc;

    @Test
    @Order(1)
    void rejectsAnonymousAndInvalidCredentials() throws Exception {
        mvc.perform(get("/api/v1/keys")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/auth/token").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"wrong-password-1\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @Order(2)
    void runsMasterKeyCeremonyAndPaymentOperations() throws Exception {
        var admin = login("admin", "Admin-Password-2026");
        call(admin, post("/api/v1/users"), """
                {"username":"carol","password":"Carol-Password-2026","roles":["KEY_CUSTODIAN"]}""")
                .andExpect(status().isCreated());
        var carol = login("carol", "Carol-Password-2026");

        call(admin, get("/api/v1/security-module"), null).andExpect(jsonPath("$.state").value("UNINITIALIZED"));
        mvc.perform(get("/actuator/health/operational")).andExpect(status().isServiceUnavailable());
        mvc.perform(get("/actuator/health/readiness")).andExpect(status().isOk());
        call(admin, post("/api/v1/keys"), keySpec("too-early", "AES_256", "MAC"))
                .andExpect(status().isServiceUnavailable());

        call(admin, post("/api/v1/security-module/initialization"), "{\"componentsRequired\":2}")
                .andExpect(status().isOk());
        call(admin, post("/api/v1/security-module/components"), component("11"))
                .andExpect(jsonPath("$.ceremonyComponentsSubmitted").value(1));
        call(admin, post("/api/v1/security-module/components"), component("22"))
                .andExpect(status().isUnprocessableContent());
        call(carol, post("/api/v1/security-module/components"), component("22"))
                .andExpect(jsonPath("$.state").value("OPERATIONAL"))
                .andExpect(jsonPath("$.masterKeyCheckValue").isNotEmpty());

        mvc.perform(get("/actuator/health/operational")).andExpect(status().isOk());

        call(carol, post("/api/v1/keys"), keySpec("forbidden", "AES_256", "MAC"))
                .andExpect(status().isForbidden());

        var tdesPek = id(call(admin, post("/api/v1/keys"), keySpec("terminal-pek", "TDES_2KEY", "PIN_ENCRYPTION"))
                .andExpect(status().isCreated()));
        var aesPek = id(call(admin, post("/api/v1/keys"), keySpec("network-pek", "AES_256", "PIN_ENCRYPTION")));

        var iso0 = (String) JsonPath.read(body(call(admin, post("/api/v1/crypto/pin-blocks"), """
                {"keyId":"%s","format":"ISO_0","pin":"1234","pan":"4111111111111111"}""".formatted(tdesPek))), "$.pinBlock");
        var iso4 = (String) JsonPath.read(body(call(admin, post("/api/v1/crypto/pin-blocks/translation"), """
                {"sourceKeyId":"%s","sourceFormat":"ISO_0","destinationKeyId":"%s","destinationFormat":"ISO_4",
                 "pinBlock":"%s","pan":"4111111111111111"}""".formatted(tdesPek, aesPek, iso0))), "$.pinBlock");
        call(admin, post("/api/v1/crypto/pin-blocks/translation"), """
                {"sourceKeyId":"%s","sourceFormat":"ISO_4","destinationKeyId":"%s","destinationFormat":"ISO_0",
                 "pinBlock":"%s","pan":"4111111111111111"}""".formatted(aesPek, tdesPek, iso4))
                .andExpect(jsonPath("$.pinBlock").value(iso0));
    }

    @Test
    @Order(3)
    void signsWithPostQuantumKeysAndKeepsAnIntactAuditChain() throws Exception {
        var admin = login("admin", "Admin-Password-2026");
        var signingKey = id(call(admin, post("/api/v1/keys"), keySpec("release-signing", "ML_DSA_65", "DIGITAL_SIGNATURE"))
                .andExpect(jsonPath("$.postQuantum").value(true))
                .andExpect(jsonPath("$.publicKey").isNotEmpty()));
        var data = HexFormat.of().formatHex("release 1.0.0".getBytes(StandardCharsets.UTF_8));

        var signature = (String) JsonPath.read(body(call(admin, post("/api/v1/crypto/signatures"),
                "{\"keyId\":\"%s\",\"data\":\"%s\"}".formatted(signingKey, data))), "$.signature");

        call(admin, post("/api/v1/crypto/signatures/verification"),
                "{\"keyId\":\"%s\",\"data\":\"%s\",\"signature\":\"%s\"}".formatted(signingKey, data, signature))
                .andExpect(jsonPath("$.valid").value(true));
        call(admin, get("/api/v1/audit-events/verification"), null)
                .andExpect(jsonPath("$.intact").value(true));
        var total = (Integer) JsonPath.read(body(call(admin, get("/api/v1/audit-events"), null)), "$.total");
        assertThat(total).isGreaterThan(10);
    }

    private String login(String username, String password) throws Exception {
        var result = mvc.perform(post("/api/v1/auth/token").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, password)))
                .andExpect(status().isOk());
        return JsonPath.read(body(result), "$.accessToken");
    }

    private ResultActions call(String token, MockHttpServletRequestBuilder request,
                               String json) throws Exception {
        request.header("Authorization", "Bearer " + token);
        if (json != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(json);
        }
        return mvc.perform(request);
    }

    private static String keySpec(String alias, String algorithm, String usage) {
        return "{\"alias\":\"%s\",\"algorithm\":\"%s\",\"usage\":\"%s\"}".formatted(alias, algorithm, usage);
    }

    private static String component(String byteHex) {
        return "{\"component\":\"%s\"}".formatted(byteHex.repeat(32));
    }

    private static String id(ResultActions result) throws Exception {
        return JsonPath.read(body(result), "$.id");
    }

    private static String body(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString();
    }
}
