package com.example.gatekeeper.apimanagement.repository;

import com.example.gatekeeper.apimanagement.entity.ManagementUser;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ManagementUserRepository extends JpaRepository<ManagementUser,Long> {

    Optional<ManagementUser> findByUsername(String username);
    Optional<ManagementUser> findByOrganizationId(Long organizationId);
    boolean existsByUsername(String username);
}
