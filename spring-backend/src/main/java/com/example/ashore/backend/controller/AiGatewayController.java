package com.example.ashore.backend.controller;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Spring Boot 业务网关控制器：
 * Android 前端只与本服务通信，由本服务统一鉴权/校验/转发至 Python FastAPI AI 微服务。
 */
@RestController
@RequestMapping("/api")
@CrossOrigin(origins = "*")
public class AiGatewayController {

    private final RestClient restClient;
    private final String pythonAiBaseUrl;

    public AiGatewayController(@Value("${ashore.python-ai.base-url}") String pythonAiBaseUrl) {
        this.pythonAiBaseUrl = pythonAiBaseUrl.endsWith("/")
                ? pythonAiBaseUrl.substring(0, pythonAiBaseUrl.length() - 1)
                : pythonAiBaseUrl;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout((int) Duration.ofSeconds(10).toMillis());
        factory.setReadTimeout((int) Duration.ofSeconds(60).toMillis());
        this.restClient = RestClient.builder()
                .baseUrl(this.pythonAiBaseUrl)
                .requestFactory(factory)
                .build();
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("status", "ok");
        resp.put("service", "ashore-spring-backend");
        resp.put("python_ai_url", pythonAiBaseUrl);
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> pyHealth = restClient.get()
                    .uri("/health")
                    .retrieve()
                    .body(Map.class);
            resp.put("python_ai", pyHealth);
        } catch (Exception e) {
            resp.put("python_ai", Map.of("status", "unreachable", "error", e.getMessage()));
        }
        return resp;
    }

    @PostMapping(value = "/ai/chat", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> chat(@RequestBody Map<String, Object> body) {
        Object msg = body.get("message");
        if (msg == null || msg.toString().trim().isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "message 不能为空"));
        }
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> pyResp = restClient.post()
                    .uri("/ai/chat")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(Map.class);
            return ResponseEntity.ok(pyResp);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(Map.of(
                    "error", "Python AI 微服务调用失败，请确认 python-ai (8001) 已启动",
                    "detail", e.getMessage() == null ? "" : e.getMessage()
            ));
        }
    }

    @PostMapping(value = "/ai/knowledge", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> addKnowledge(@RequestBody Map<String, Object> body) {
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> pyResp = restClient.post()
                    .uri("/ai/knowledge")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(Map.class);
            return ResponseEntity.ok(pyResp);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(Map.of(
                    "error", "写入考研知识库失败",
                    "detail", e.getMessage() == null ? "" : e.getMessage()
            ));
        }
    }
}
