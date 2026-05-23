package com.bryan.orchid.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI orchidServiceOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Orchid Service API")
                        .description("Manages orchids, categories and stock. Runs on port 8081.")
                        .version("v1.0")
                        .contact(new Contact().name("Bryan").email("bryan@example.com")));
    }
}
