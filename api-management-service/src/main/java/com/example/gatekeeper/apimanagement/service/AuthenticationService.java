package com.example.gatekeeper.apimanagement.service;

import com.example.gatekeeper.apimanagement.repository.ManagementUserRepository;
import org.springframework.stereotype.Service;

@Service
public class AuthenticationService {
    private final ManagementUserRepository managementUserRepository;
    public AuthenticationService(ManagementUserRepository managementUserRepository){
        this.managementUserRepository=managementUserRepository;
    }
}
