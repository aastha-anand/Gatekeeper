package com.example.gatekeeper.apimanagement.dto.request;

import com.example.gatekeeper.apimanagement.entity.OrganizationStatus;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class OrganizationStatusRequest {
    @NotNull
    private OrganizationStatus status;
}
