package com.example.gatekeeper.gateway.dto;

import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
public class GatewayErrorResponse {
    private int status;
    private String message;
    private String correlationId;
    private LocalDateTime timeStamp;
}
