package com.linkverse.configuration;

import io.swagger.v3.oas.models.*;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.*;

import org.springframework.context.annotation.*;

@Configuration
public class OpenApiConfig {
    @Bean
    OpenAPI api() {
        return new OpenAPI()
                .info(
                        new Info()
                                .title("LinkVerse API")
                                .version("1.0.0")
                                .description(
                                        "Register or login, then paste accessToken into Authorize. Opaque Bearer sessions expire after 24 hours. Real and synthetic analytics are separate. Redirects return HTTP 302; management APIs return a data/meta envelope."))
                .components(
                        new Components()
                                .addSecuritySchemes(
                                        "session",
                                        new SecurityScheme()
                                                .type(SecurityScheme.Type.HTTP)
                                                .scheme("bearer")
                                                .bearerFormat("opaque session token")))
                .addSecurityItem(new SecurityRequirement().addList("session"));
    }
}
