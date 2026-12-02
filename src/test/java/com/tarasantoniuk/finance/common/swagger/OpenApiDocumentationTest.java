package com.tarasantoniuk.finance.common.swagger;

import com.tarasantoniuk.finance.common.BaseIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Guards the generated OpenAPI document: version, shared error responses and the examples
 * that make the purchase endpoints usable from Swagger UI.
 */
@AutoConfigureMockMvc
@TestPropertySource(properties = "springdoc.api-docs.enabled=true")
class OpenApiDocumentationTest extends BaseIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private JsonNode api;

    @BeforeEach
    void loadApiDocs() throws Exception {
        String json = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        api = objectMapper.readTree(json);
    }

    @Test
    void versionComesFromTheBuild() {
        assertThat(api.at("/info/version").asString()).matches("\\d+\\.\\d+\\.\\d+.*");
    }

    @Test
    void protectedEndpointsDocumentSharedErrorResponses() {
        JsonNode responses = api.at("/paths/~1api~1items~1{id}/get/responses");

        assertThat(responses.has("401")).isTrue();
        assertThat(responses.has("403")).isTrue();
        assertThat(responses.has("404")).isTrue();
        assertThat(responses.at("/401/content/application~1json/schema/$ref").asString())
                .isEqualTo("#/components/schemas/ErrorResponse");
        assertThat(api.at("/components/schemas/ErrorResponse").isMissingNode()).isFalse();
    }

    @Test
    void publicEndpointsDoNotClaim403() {
        JsonNode login = api.at("/paths/~1api~1auth~1login/post/responses");

        assertThat(login.has("403") && login.at("/403/description").asString().startsWith("Authenticated but not allowed"))
                .isFalse();
        assertThat(login.has("400")).isTrue();
    }

    @Test
    void purchaseInvoiceCreateHasAnExampleAndConflict() {
        JsonNode create = api.at("/paths/~1api~1purchase-invoices/post");

        assertThat(create.at("/requestBody/content/application~1json/examples").size()).isEqualTo(1);
        assertThat(create.at("/responses/409/description").asString()).contains("already registered");
    }

    @Test
    void bankPaymentPostDocumentsBusinessRules() {
        JsonNode responses = api.at("/paths/~1api~1v1~1bank-payments~1{id}~1post/post/responses");

        assertThat(responses.has("409")).isTrue();
        assertThat(responses.has("422")).isTrue();
    }
}
