package com.example.gatekeeper.apimanagement.controller;

import com.example.gatekeeper.apimanagement.dto.response.HealthResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/health")
public class HealthController {
    private String name;
    private String message;


    public HealthController(@Value("${app.info.name}") String name,
                            @Value("${app.info.description}") String message){
        this.name=name;
        this.message=message;
    }

    @GetMapping
    public ResponseEntity<HealthResponse> health(){
        return ResponseEntity.ok(new HealthResponse(name,message,"UP"));
    }
}
