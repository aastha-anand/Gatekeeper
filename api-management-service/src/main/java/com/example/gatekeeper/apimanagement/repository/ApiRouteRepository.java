package com.example.gatekeeper.apimanagement.repository;


import com.example.gatekeeper.apimanagement.entity.ApiRoute;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ApiRouteRepository extends JpaRepository<ApiRoute, Long> {

        List<ApiRoute> findAllByOrganizationId(Long organizationId);

        List<ApiRoute> findAllByActiveTrueAndOrganizationStatus(com.example.gatekeeper.apimanagement.entity.OrganizationStatus status);

        Optional<ApiRoute> findByIdAndOrganizationId(Long id, Long organizationId);

        boolean existsByOrganizationIdAndRouteId(Long organizationId, String routeId);
}

