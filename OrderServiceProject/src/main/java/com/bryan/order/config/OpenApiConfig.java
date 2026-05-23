package com.bryan.order.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI orderServiceOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Order Service API")
                        .description("Manages orders. Calls Account & Orchid services via OpenFeign. Runs on port 8082.")
                        .version("v1.0")
                        .contact(new Contact().name("Bryan").email("bryan@example.com")));
    }
}
