package com.example.demo.dto;

import lombok.Data;

import java.util.Map;

@Data
public class WorkflowRequest {

    private String processId;
    private Long processInstanceKey;
    private Long userTaskKey;
    private Map<String, Object> variables;

}
