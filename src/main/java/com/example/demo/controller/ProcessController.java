package com.example.demo.controller;

import com.example.demo.dto.TaskSearchRequest;
import com.example.demo.dto.WorkflowRequest;
import com.example.demo.service.FormService;
//import com.example.demo.service.TaskService;
import io.camunda.client.CamundaClient;
import io.camunda.client.api.search.response.ProcessInstance;
import io.camunda.client.api.search.response.UserTask;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@CrossOrigin(origins = "http://localhost:5173")
@RestController
public class ProcessController {

    @Autowired
    private CamundaClient camundaClient;

    @Autowired
    private FormService formService;

  //All in one endpoint
    @PostMapping("/workflow")
    public ResponseEntity<?> workflow(@RequestBody WorkflowRequest request) {

        //START PROCESS
        if (request.getProcessId() != null && request.getProcessInstanceKey() == null && request.getUserTaskKey() == null && request.getVariables() != null) {


            return ResponseEntity.ok(formService.startProcess(request.getProcessId(),request.getVariables()));
        }

        // SEARCH PROCESS
        if (request.getProcessInstanceKey() != null && request.getUserTaskKey() == null) {

            return ResponseEntity.ok(
                    formService.searchUserTask(request.getProcessInstanceKey())
            );
        }
        //Complete task
        if (request.getUserTaskKey() != null && request.getVariables() != null){
            return ResponseEntity.ok(
                    formService.completeUserTask(request.getUserTaskKey(), request.getVariables())
            );
        }
        // GET FORM SCHEMA
        if (request.getUserTaskKey() != null ) {

            return ResponseEntity.ok(
                    formService.getFormSchema(request.getUserTaskKey())
            );
        }
        return ResponseEntity.badRequest().body("Invalid request input");
    }
    @PostMapping("/tasks/search")
    public ResponseEntity<?> searchTasks(@RequestBody TaskSearchRequest request) {

        try {
            List<Map<String, Object>> result = formService.searchProcessInstancesDynamic(request);

            if (result.isEmpty()) {
                return ResponseEntity.status(HttpStatus.NO_CONTENT)
                        .body("No process instances found");
            }

            return ResponseEntity.ok(result);

        } catch (Exception e) {

            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("Error while searching tasks: " + e.getMessage());
        }
    }
    @GetMapping("/tasks")
    public List<Map<String, Object>> getTasks(
            @RequestParam(required = false) String processId) {

        return formService.getAllActiveUserTasks(processId);
    }

}
