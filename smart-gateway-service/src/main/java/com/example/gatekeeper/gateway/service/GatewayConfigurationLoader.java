package com.example.gatekeeper.gateway.service;

import com.example.gatekeeper.gateway.client.ManagementApiClient;
import com.example.gatekeeper.gateway.dto.GatewayRoute;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class GatewayConfigurationLoader implements ApplicationRunner {

    private final ManagementApiClient managementApiClient;

    public GatewayConfigurationLoader(ManagementApiClient managementApiClient){
        this.managementApiClient=managementApiClient;
    }

    @Override
    public void run(ApplicationArguments arguments){
        refresh();
    }

    public void refresh(){
        List<GatewayRoute> routes=managementApiClient.fetchActiveRoutes();
        routeRegistry.replaceAll(routes);
    }
}
