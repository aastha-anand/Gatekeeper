package com.example.gatekeeper.analytics.controller;


import com.example.gatekeeper.analytics.dto.response.HealthResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/health")
public class HealthController {
    private String name;
    private String appdesc;

    public HealthController(@Value("${app.info.name}") String name,
                            @Value("${app.info.description}") String appdesc){
        this.name=name;
        this.appdesc=appdesc;
    }

    @GetMapping
    public ResponseEntity<HealthResponse> health(){
        return ResponseEntity.ok(new HealthResponse(name,appdesc,"UP"));
    }
}

