package com.example.demo.dto;

import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
public class TaskSearchRequest {

    private Long processInstanceKey;
    private List<Long> processInstanceKeys;

    private String bpmnProcessId;
    private Long processDefinitionKey;
    private List<Long> processDefinitionKeys;

    private String startDateFrom;
    private String startDateTo;
    private String endDateFrom;
    private String endDateTo;

    private String state;
    private String elementId;

    private Map<String, Object> processVariables;

    private Integer page;
    private Integer size;
    private Boolean hasIncident;
    private String assignee;

    private String candidateGroup;

    private String candidateUser;

}