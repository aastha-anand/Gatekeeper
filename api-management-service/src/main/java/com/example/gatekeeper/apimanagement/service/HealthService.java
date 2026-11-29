package com.example.gatekeeper.apimanagement.service;

import com.example.gatekeeper.apimanagement.dto.response.HealthResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class HealthService {
    private final JdbcTemplate jdbcTemplate;

    public String getHealth(){
        String databaseStatus="DOWN";

        try{
            Integer result=jdbcTemplate.queryForObject("SELECT 1",Integer.class);
            if(Integer.valueOf(1).equals(result)){
                databaseStatus="UP";
            }
        }
        catch (Exception e){
            System.out.println("Mysql health check failed"+e.getMessage());
        }
        return databaseStatus;
    }
}
