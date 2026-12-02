package com.tarasantoniuk.finance.common.swagger;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class SwaggerConfig {

    private static final String API_DESCRIPTION = """
            Accounting backend: banking with event-sourced balances, purchases, sales and counterparty settlements.

            **Authentication**: `POST /api/auth/login` (or `/api/auth/google`) returns an access token;             click **Authorize** and paste it. The refresh token is an HttpOnly cookie, never in a body.

            **Purchase loop**
            1. `POST /api/items` — catalog entry for a service or good (unit code, VAT category and rate).
            2. `POST /api/contracts` — a `SUPPLIER` contract with the supplier; settlements are kept per contract.
            3. `POST /api/purchase-invoices` with `contractId` — draft invoice from a supplier; totals and VAT breakdown are computed.
            4. `POST /api/purchase-invoices/{id}/post` — opens the debt to the supplier.
            5. `POST /api/v1/bank-payments` with type `SUPPLIER_PAYMENT`, `contractId` and optional `allocations`, then             `POST /api/v1/bank-payments/{id}/post` — settles invoices (listed ones, otherwise oldest due date first;             the rest becomes a prepayment).
            6. `GET /api/settlements/balances` — balance per counterparty, broken down by contract and document.

            **Sales loop**
            1. `POST /api/contracts` — a `CUSTOMER` contract with the customer.
            2. `POST /api/sales-invoices` with `contractId` — draft invoice to the customer.
            3. `POST /api/sales-invoices/{id}/post` — assigns the number (SI-2026-00001) and opens the customer's debt.
            4. `GET /api/settlements/receivables` — what customers owe, with the overdue part.

            **Errors** share one body: `status`, `error`, `message`, `path`, `timestamp`, `validationErrors`.             401 = no valid identity, 403 = not allowed, 409 = state conflict (wrong document status,             duplicate, settlements by other documents).
            """;

    @Value("${server.port:8080}")
    private String serverPort;

    @Value("${app.version:dev}")
    private String appVersion;

    @Bean
    public OpenAPI customOpenAPI() {
        Server localServer = new Server();
        localServer.setUrl("http://localhost:" + serverPort);
        localServer.setDescription("Local development server");

        Server productionServer = new Server();
        productionServer.setUrl("https://api.tarasantoniuk.com");
        productionServer.setDescription("Production server");

        Contact contact = new Contact();
        contact.setName("API Support Team");
        contact.setEmail("bronya2004@gmail.com");

        License license = new License();
        license.setName("Apache 2.0");
        license.setUrl("https://www.apache.org/licenses/LICENSE-2.0.html");

        Info info = new Info()
                .title("Finance Accounting System API")
                .version(appVersion)
                .description(API_DESCRIPTION)
                .contact(contact)
                .license(license);

        SecurityScheme bearerAuth = new SecurityScheme()
                .type(SecurityScheme.Type.HTTP)
                .scheme("bearer")
                .bearerFormat("JWT")
                .description("Enter JWT access token");

        return new OpenAPI()
                .info(info)
                .servers(List.of(productionServer, localServer))
                .components(new Components()
                        .addSecuritySchemes("bearerAuth", bearerAuth))
                .addSecurityItem(new SecurityRequirement().addList("bearerAuth"));
    }
}