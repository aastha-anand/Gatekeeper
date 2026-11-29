package com.example.gatekeeper.apimanagement.controller;

import com.example.gatekeeper.apimanagement.dto.response.HealthResponse;
import com.example.gatekeeper.apimanagement.service.HealthService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;

@RestController
@RequestMapping("/health")
public class HealthController {
    public final HealthService healthService;

    public HealthController(HealthService healthService){
        this.healthService=healthService;
    }

    @GetMapping
    public ResponseEntity<HealthResponse> health(){

        String dbstatus=healthService.getHealth();
        return ResponseEntity.ok(new HealthResponse("UP",dbstatus, LocalDateTime.now()));
    }
}
