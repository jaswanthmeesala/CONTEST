package com.cartpool;

import org.springframework.boot.SpringApplication;

public class LocalApplication {
    public static void main(String[] args) {
        SpringApplication.from(CartPoolApplication::main)
                .with(LocalDatabase.class)
                .withAdditionalProfiles("local")
                .run(args);
    }
}
