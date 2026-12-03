package com.example.gatekeeper.apimanagement.service;

import com.example.gatekeeper.apimanagement.dto.request.RouteRequest;
import com.example.gatekeeper.apimanagement.dto.response.RouteResponse;
import com.example.gatekeeper.apimanagement.entity.ApiRoute;
import com.example.gatekeeper.apimanagement.entity.Organization;
import com.example.gatekeeper.apimanagement.exception.ApiException;
import com.example.gatekeeper.apimanagement.repository.ApiRouteRepository;
import com.example.gatekeeper.apimanagement.repository.ControlPlaneAuditRecordRepository;
import com.example.gatekeeper.apimanagement.repository.RouteConfigurationVersionRepository;
import jakarta.transaction.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.List;


@Service
public class RouteService {
    private final ApiRouteRepository apiRouteRepository;
    private final RouteConfigurationVersionRepository versionRepository;
    private final ControlPlaneAuditRecordRepository auditRecordRepository;
    private final TenantContext tenantContext;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    public RouteService(ApiRouteRepository apiRouteRepository,
                        RouteConfigurationVersionRepository versionRepository,
                        ControlPlaneAuditRecordRepository auditRecordRepository, TenantContext tenantContext,
                        AuditService auditService, ObjectMapper objectMapper) {
        this.apiRouteRepository = apiRouteRepository;
        this.versionRepository = versionRepository;
        this.auditRecordRepository = auditRecordRepository;
        this.tenantContext = tenantContext;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
    }

    public RouteResponse create(RouteRequest request){
        long startedAt=System.nanoTime();

        Organization organization=tenantContext.getOrganization();
        validate(request,organization);

        if(apiRouteRepository.existsByOrganizationIdAndRouteId(organization.getId(), request.getRouteId())){
            throw new ApiException(HttpStatus.CONFLICT,"Route ID already exists for this organization");
        }

        ApiRoute route=new ApiRoute();
        route.setOrganization(organization);
        route.setConfigurationVersion(1L);
        route.setCreatedAt(LocalDateTime.now());
        apply(route,"CREATED");

        saveVersion(route,"CREATED");

        auditService.record(organization,"CREATED_ROUTE",
                "API_ROUTE",route.getRouteId(),startedAt,
                "Route configuration version 1 created");
        return RouteResponse.from(route);

    }

    @Transactional(readonly=true)
    public List<RouteResponse> findAllForTentant(){

    }
}
