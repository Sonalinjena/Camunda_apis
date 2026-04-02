package com.example.demo;
import io.camunda.client.CamundaClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
@SpringBootApplication
public class DemoApplication {
    @Autowired
    private CamundaClient client;
	public static void main(String[] args) {
		SpringApplication.run(DemoApplication.class, args);
        System.out.println("hello world");
	}
}
