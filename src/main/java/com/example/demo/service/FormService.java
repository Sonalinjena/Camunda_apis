package com.example.demo.service;

import com.example.demo.dto.TaskSearchRequest;
import com.example.demo.dto.WorkflowResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.camunda.client.CamundaClient;
import io.camunda.client.api.response.ProcessInstanceEvent;
import io.camunda.client.api.search.enums.ProcessInstanceState;
import io.camunda.client.api.search.enums.UserTaskState;
import io.camunda.client.api.search.filter.ProcessInstanceFilter;
import io.camunda.client.api.search.filter.UserTaskFilter;
import io.camunda.client.api.search.response.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.OffsetDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class FormService {
    private static final Logger logger = LoggerFactory.getLogger(FormService.class);
    @Autowired
    private CamundaClient camundaClient;

    //  Start process
    public WorkflowResponse startProcess(String processId, Map<String, Object> variables) {

        ProcessInstanceEvent response = camundaClient.newCreateInstanceCommand()
                .bpmnProcessId(processId)
                .latestVersion()
                .variables(variables)
                .send()
                .join();

        Long processInstanceKey = response.getProcessInstanceKey();
        try {
            Thread.sleep(1000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        SearchResponse<UserTask> taskResponse = camundaClient.newUserTaskSearchRequest()
                .filter(f -> f.processInstanceKey(processInstanceKey))
                .send()
                .join();
        List<Long> taskKeys = new ArrayList<>();

        if (taskResponse != null && taskResponse.items() != null) {
            for (UserTask task : taskResponse.items()) {
                System.out.println("Task Name: " + task.getName());
                taskKeys.add(task.getUserTaskKey());
            }
        }

        return new WorkflowResponse(processInstanceKey, taskKeys);
    }

    // Search user task using process instance key
    public List<UserTask> searchUserTask(Long processInstanceKey) {
        try {
            SearchResponse<UserTask> response = camundaClient.newUserTaskSearchRequest()
                    .filter(f -> f.processInstanceKey(processInstanceKey))
                    .send()
                    .join();

            return response.items();
        } catch (Exception e) {
            throw new RuntimeException(" Failed to search process: " + e.getMessage());
        }
    }

    // Get form schema using user task key
    public Map<String, Object> getFormSchema(Long userTaskKey) {

        try {
            // Get form
            Form form = camundaClient.newUserTaskGetFormRequest(userTaskKey)
                    .send()
                    .join();

            ObjectMapper mapper = new ObjectMapper();
            Object schemaJson = mapper.readValue(form.getSchema().toString(), Object.class);


            UserTask task = camundaClient.newUserTaskSearchRequest()
                    .filter(f -> f.userTaskKey(userTaskKey))
                    .send()
                    .join()
                    .items()
                    .get(0);
            logger.info("UserTask found key={}, name={}, instanceKey={}",
                    task.getUserTaskKey(),
                    task.getName(),
                    task.getProcessInstanceKey());
            Long processInstanceKey = task.getProcessInstanceKey();


            Map<String, Object> result = new HashMap<>();
            result.put("processInstanceKey", processInstanceKey);
            result.put("userTaskKey", userTaskKey);
            result.put("formSchema", schemaJson);

            return result;

        } catch (Exception e) {
            throw new RuntimeException("Failed to get form schema: " + e.getMessage());
        }
    }

    //  Complete User Task
    public String completeUserTask(Long userTaskKey, Map<String, Object> variables) {

        try {
            if (userTaskKey == null) {
                throw new RuntimeException(" userTaskKey cannot be null");
            }

            camundaClient.newUserTaskCompleteCommand(userTaskKey)
                    .variables(variables)
                    .send()
                    .join();

            return " User task completed successfully";
        } catch (Exception ex) {
            throw new RuntimeException(" Failed to complete user task: " + ex.getMessage());
        }
    }
    public List<Map<String, Object>> searchProcessInstancesDynamic(TaskSearchRequest request) {
        try {
            List<UserTask> tasks = new ArrayList<>();
            // ================= PRIMARY PROCESS INSTANCE SEARCH =================
            if (request.getProcessInstanceKey() != null) {
                SearchResponse<ProcessInstance> instanceResponse =
                        camundaClient.newProcessInstanceSearchRequest()
                                .filter(f -> {
                                    f.processInstanceKey(request.getProcessInstanceKey());
                                    applyCommonFilters(f, request); // applies state, date, incident
                                })
                                .send()
                                .join();
                for (ProcessInstance instance : instanceResponse.items()) {
                    SearchResponse<UserTask> response =
                            camundaClient.newUserTaskSearchRequest()
                                    .filter(f -> {
                                        f.processInstanceKey(instance.getProcessInstanceKey());
                                        // apply common task filters
                                        applyCommonFilters(f, request);
                                        // enforce state filter
                                        if (request.getState() != null) {
                                            try {
                                                f.state(UserTaskState.valueOf(request.getState().toUpperCase()));
                                            } catch (IllegalArgumentException ignored) {}
                                        }
                                    })
                                    .send()
                                    .join();
                    tasks.addAll(response.items());
                }
            }
            // MULTIPLE INSTANCE KEYS
            else if (request.getProcessInstanceKeys() != null &&
                    !request.getProcessInstanceKeys().isEmpty()) {
                for (Long key : request.getProcessInstanceKeys()) {
                    // Search ProcessInstance with filters
                    SearchResponse<ProcessInstance> instanceResponse =
                            camundaClient.newProcessInstanceSearchRequest()
                                    .filter(f -> {
                                        f.processInstanceKey(key);
                                        applyCommonFilters(f, request); // applies state, date, incident
                                    })
                                    .send()
                                    .join();
                    //  Fetch tasks for filtered instances
                    for (ProcessInstance instance : instanceResponse.items()) {
                        SearchResponse<UserTask> response =
                                camundaClient.newUserTaskSearchRequest()
                                        .filter(f -> {
                                            f.processInstanceKey(instance.getProcessInstanceKey());
                                            // apply common task filters
                                            applyCommonFilters(f, request);
                                            // enforce state filter
                                            if (request.getState() != null) {
                                                try {
                                                    f.state(UserTaskState.valueOf(request.getState().toUpperCase()));
                                                } catch (IllegalArgumentException ignored) {}
                                            }
                                        })
                                        .send()
                                        .join();
                        tasks.addAll(response.items());
                    }
                }
            }
            // PROCESS DEFINITION KEYS
            else if (request.getProcessDefinitionKeys() != null &&
                    !request.getProcessDefinitionKeys().isEmpty()) {
                for (Long key : request.getProcessDefinitionKeys()) {
                    //  Search ProcessInstances using definition key
                    SearchResponse<ProcessInstance> instanceResponse =
                            camundaClient.newProcessInstanceSearchRequest()
                                    .filter(f -> {
                                        f.processDefinitionKey(key);
                                        applyCommonFilters(f, request); // state, date, incident
                                    })
                                    .send()
                                    .join();
                    // STEP 2: Fetch UserTasks for filtered instances
                    for (ProcessInstance instance : instanceResponse.items()) {
                        SearchResponse<UserTask> response =
                                camundaClient.newUserTaskSearchRequest()
                                        .filter(f -> {
                                            f.processInstanceKey(instance.getProcessInstanceKey());
                                            // apply common task filters
                                            applyCommonFilters(f, request);
                                            // enforce state filter
                                            if (request.getState() != null) {
                                                try {
                                                    f.state(UserTaskState.valueOf(request.getState().toUpperCase()));
                                                } catch (IllegalArgumentException ignored) {}
                                            }
                                        })
                                        .send()
                                        .join();
                        tasks.addAll(response.items());
                    }
                }
            }
            // BPMN PROCESS ID
            else if (request.getBpmnProcessId() != null &&
                    !request.getBpmnProcessId().isEmpty()) {

                SearchResponse<ProcessDefinition> defRes =
                        camundaClient.newProcessDefinitionSearchRequest()
                                .filter(f -> f.processDefinitionId(request.getBpmnProcessId()))
                                .send()
                                .join();

                Optional<ProcessDefinition> latestDef =
                        defRes.items().stream()
                                .max(Comparator.comparingInt(ProcessDefinition::getVersion));

                if (latestDef.isPresent()) {

                    Long definitionKey = latestDef.get().getProcessDefinitionKey();

                    // Search process instances first
                    SearchResponse<ProcessInstance> instanceResponse =
                            camundaClient.newProcessInstanceSearchRequest()
                                    .filter(f -> {
                                        f.processDefinitionKey(definitionKey);
                                        applyCommonFilters(f, request);
                                    })
                                    .send()
                                    .join();

                    for (ProcessInstance instance : instanceResponse.items()) {

                        SearchResponse<UserTask> response =
                                camundaClient.newUserTaskSearchRequest()
                                        .filter(f -> {
                                            f.processInstanceKey(instance.getProcessInstanceKey());
                                            applyCommonFilters(f, request);
                                        })
                                        .send()
                                        .join();

                        tasks.addAll(response.items());
                    }
                }
            }
            // ================= ELEMENT ID SEARCH (USER TASK DIRECT) =================
            if (request.getElementId() != null && !request.getElementId().isEmpty() &&request.getProcessInstanceKey() == null &&
                    (request.getProcessInstanceKeys() == null || request.getProcessInstanceKeys().isEmpty()) &&
                    (request.getProcessDefinitionKeys() == null || request.getProcessDefinitionKeys().isEmpty()) &&
                    request.getBpmnProcessId() == null) {
                List<Map<String, Object>> result = new ArrayList<>();
                SearchResponse<UserTask> response =
                        camundaClient.newUserTaskSearchRequest()
                                .filter(f -> {
                                    if (request.getElementId() != null) {
                                        f.elementId(request.getElementId());
                                    }
                                    if (request.getBpmnProcessId() != null) {
                                        f.bpmnProcessId(request.getBpmnProcessId());
                                    }
                                    if (request.getState() != null) {
                                        f.state(UserTaskState.valueOf(request.getState()));
                                    }
                                })
                                .send()
                                .join();
                if (response.items().isEmpty()) {
                    Map<String, Object> msg = new HashMap<>();
                    msg.put("message", "No matching user tasks found");
                    return List.of(msg);
                }
                for (UserTask task : response.items()) {
                    Map<String, Object> map = new LinkedHashMap<>();
                    map.put("userTask", task);
                    result.add(map);
                }
                return result;
            }
            // ================= STATE / DATE SEARCH =================
            boolean noPrimaryFilter =
                    request.getProcessInstanceKey() == null &&
                            request.getProcessInstanceKeys() == null &&
                            request.getProcessDefinitionKeys() == null &&
                            request.getBpmnProcessId() == null;
            if (tasks.isEmpty() && noPrimaryFilter) {
                SearchResponse<UserTask> response =
                        camundaClient.newUserTaskSearchRequest()
                                .filter(f -> applyCommonFilters(f, request))
                                .page(p -> p.from(request.getPage() != null ? request.getPage() : 0)
                                        .limit(request.getSize() != null ? request.getSize() : 50))
                                .send()
                                .join();
                tasks.addAll(response.items());
            }
            if (tasks.isEmpty()) {
                Map<String, Object> response = new HashMap<>();
                response.put("message", "NOT FOUND");
                return List.of(response);
            }
            // ================= FINAL RESPONSE =================
            Map<Long, Map<String, Object>> groupedResult = new LinkedHashMap<>();
            for (UserTask task : tasks) {
                Long instanceKey = task.getProcessInstanceKey();
                if (!groupedResult.containsKey(instanceKey)) {
                    Map<String, Object> combined = new LinkedHashMap<>();
                    // fetch process instance only once
                    SearchResponse<ProcessInstance> instanceResponse =
                            camundaClient.newProcessInstanceSearchRequest()
                                    .filter(f -> f.processInstanceKey(instanceKey))
                                    .send()
                                    .join();
                    if (!instanceResponse.items().isEmpty()) {
                        combined.put("processInstance", instanceResponse.items().get(0));
                    }
                    combined.put("userTasks", new ArrayList<UserTask>());
                    groupedResult.put(instanceKey, combined);
                }
                List<UserTask> userTasks =
                        (List<UserTask>) groupedResult.get(instanceKey).get("userTasks");
                userTasks.add(task);
            }
            return new ArrayList<>(groupedResult.values());
        }
        catch (Exception e) {
            throw new RuntimeException("Error while searching process instances: " + e.getMessage());
        }
    }
    private void applyCommonFilters(UserTaskFilter f, TaskSearchRequest request) {
        if (request.getAssignee() != null) {
            f.assignee(request.getAssignee());
        }
        if (request.getCandidateGroup() != null) {
            f.candidateGroup(request.getCandidateGroup());
        }
        if (request.getCandidateUser() != null) {
            f.candidateUser(request.getCandidateUser());
        }
        if (request.getElementId() != null) {
            f.elementId(request.getElementId());
        }
        if (request.getState() != null) {
            try {
                f.state(UserTaskState.valueOf(request.getState().toUpperCase()));
            } catch (IllegalArgumentException ignored) {}
        }
    }
    private void applyCommonFilters(ProcessInstanceFilter f, TaskSearchRequest request) {
        try {
            // state filter
            if (request.getState() != null) {
                try {
                    ProcessInstanceState state =
                            ProcessInstanceState.valueOf(request.getState().toUpperCase());
                    f.state(state);
                } catch (IllegalArgumentException ignored) {
                    // ignore because this state may belong to UserTaskState
                }
            }
            // start date
            if (request.getStartDateFrom() != null) {
                f.startDate(sd -> sd.gte(OffsetDateTime.parse(request.getStartDateFrom())));
            }
            if (request.getStartDateTo() != null) {
                f.startDate(sd -> sd.lte(OffsetDateTime.parse(request.getStartDateTo())));
            }
            // end date
            if (request.getEndDateFrom() != null) {
                f.endDate(ed -> ed.gte(OffsetDateTime.parse(request.getEndDateFrom())));
            }
            if (request.getEndDateTo() != null) {
                f.endDate(ed -> ed.lte(OffsetDateTime.parse(request.getEndDateTo())));
            }
            if (request.getHasIncident() != null) {
                f.hasIncident(request.getHasIncident());
            }
        } catch (Exception e) {
            throw new RuntimeException("NOT FOUND");
        }
    }
    public List<Map<String, Object>> getAllActiveUserTasks(String bpmnProcessId) {
        try {
            Long processDefinitionKey = null;
            // Resolve BPMN ID -  processDefinitionKey
            if (bpmnProcessId != null && !bpmnProcessId.isEmpty()) {
                SearchResponse<ProcessDefinition> defRes =
                        camundaClient.newProcessDefinitionSearchRequest()
                                .filter(f -> f.processDefinitionId(bpmnProcessId))
                                .send()
                                .join();
                Optional<ProcessDefinition> latestDef =
                        defRes.items().stream()
                                .max(Comparator.comparingInt(ProcessDefinition::getVersion));
                if (latestDef.isPresent()) {
                    processDefinitionKey = latestDef.get().getProcessDefinitionKey();
                }
            }
            //  Search user tasks
            Long finalProcessDefinitionKey = processDefinitionKey;
            SearchResponse<UserTask> response =
                    camundaClient.newUserTaskSearchRequest()
                            .filter(f -> {
                                f.state(UserTaskState.CREATED);
                                if (finalProcessDefinitionKey != null) {
                                    f.processDefinitionKey(finalProcessDefinitionKey);
                                }
                            })
                            .send()
                            .join();
            List<Map<String, Object>> result = new ArrayList<>();
            for (UserTask task : response.items()) {
                Map<String, Object> map = new HashMap<>();
                map.put("taskId", task.getUserTaskKey());
                map.put("taskName", task.getElementId());
                map.put("formKey", task.getFormKey());
                map.put("processInstanceKey", task.getProcessInstanceKey());
                result.add(map);
            }
            return result;
        } catch (Exception e) {
            throw new RuntimeException("Failed to fetch user tasks: " + e.getMessage());
        }
    }
}