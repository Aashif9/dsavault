package com.dsavault.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class RootController {

    @GetMapping("/")
    public ResponseEntity<Map<String, String>> root() {
        return ResponseEntity.ok(Map.of(
                "service", "DSA Vault Backend API",
                "status", "running",
                "frontendUrl", "http://localhost:3000",
                "healthUrl", "/actuator/health"
        ));
    }
}
