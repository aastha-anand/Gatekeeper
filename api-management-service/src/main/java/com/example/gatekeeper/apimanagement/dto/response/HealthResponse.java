package com.example.gatekeeper.apimanagement.dto.response;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

@AllArgsConstructor
@Getter
@Setter
public class HealthResponse {
    private String appName;
    private String appDesc;
    private String appStatus;
}
