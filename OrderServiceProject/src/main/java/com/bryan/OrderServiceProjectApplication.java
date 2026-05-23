package com.bryan;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;

@SpringBootApplication
@EnableFeignClients(basePackages = "com.bryan.order.client")
public class OrderServiceProjectApplication {

    public static void main(String[] args) {
        SpringApplication.run(OrderServiceProjectApplication.class, args);
    }

}
