package com.tarasantoniuk.finance.common.swagger;

import com.tarasantoniuk.finance.common.ErrorResponse;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Set;

/**
 * Documents the error responses every endpoint shares, so controllers only declare the ones
 * specific to them (409 conflicts, 422 business rules). All errors use the {@link ErrorResponse} body.
 * <ul>
 *     <li>401 and 403 on every endpoint that requires authentication;</li>
 *     <li>400 on every endpoint with a request body;</li>
 *     <li>404 on every endpoint addressing a resource by path variable.</li>
 * </ul>
 * Responses an endpoint already declares are left untouched.
 */
@Component
public class ErrorResponsesOpenApiCustomizer implements OpenApiCustomizer {

    private static final String ERROR_SCHEMA_REF = "#/components/schemas/" + ErrorResponse.class.getSimpleName();

    private static final Set<String> PUBLIC_PATHS = Set.of(
            "/api/auth/register",
            "/api/auth/login",
            "/api/auth/google",
            "/api/auth/refresh",
            "/api/exchange-rates/latest/{date}");

    @Override
    public void customise(OpenAPI openApi) {
        registerErrorSchema(openApi);
        if (openApi.getPaths() == null) {
            return;
        }
        openApi.getPaths().forEach((path, pathItem) ->
                pathItem.readOperations().forEach(operation -> addStandardResponses(path, operation)));
    }

    private static void registerErrorSchema(OpenAPI openApi) {
        if (openApi.getComponents() == null) {
            openApi.setComponents(new Components());
        }
        Map<String, Schema> schemas = ModelConverters.getInstance().readAll(ErrorResponse.class);
        schemas.forEach((name, schema) -> {
            if (openApi.getComponents().getSchemas() == null
                    || !openApi.getComponents().getSchemas().containsKey(name)) {
                openApi.getComponents().addSchemas(name, schema);
            }
        });
    }

    private static void addStandardResponses(String path, Operation operation) {
        ApiResponses responses = operation.getResponses();
        if (responses == null) {
            responses = new ApiResponses();
            operation.setResponses(responses);
        }
        if (operation.getRequestBody() != null) {
            addIfAbsent(responses, "400", "Invalid request: malformed body or failed validation (see validationErrors)");
        }
        if (path.contains("{")) {
            addIfAbsent(responses, "404", "Resource not found");
        }
        if (!PUBLIC_PATHS.contains(path)) {
            addIfAbsent(responses, "401", "No valid identity: missing, expired, blacklisted or revoked access token");
            addIfAbsent(responses, "403", "Authenticated but not allowed: role or organization does not permit this");
        }
    }

    private static void addIfAbsent(ApiResponses responses, String code, String description) {
        if (responses.containsKey(code)) {
            return;
        }
        responses.addApiResponse(code, new ApiResponse()
                .description(description)
                .content(new Content().addMediaType(org.springframework.http.MediaType.APPLICATION_JSON_VALUE,
                        new MediaType().schema(new Schema<>().$ref(ERROR_SCHEMA_REF)))));
    }
}
