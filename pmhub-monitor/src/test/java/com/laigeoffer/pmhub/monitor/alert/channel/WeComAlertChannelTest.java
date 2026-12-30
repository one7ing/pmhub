package com.laigeoffer.pmhub.monitor.alert.channel;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.laigeoffer.pmhub.monitor.config.MonitorProperties;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 企业微信告警通道测试：使用本地 HttpServer 模拟 Webhook 成功、业务错误、HTTP 异常与跳过。
 */
class WeComAlertChannelTest {

    private HttpServer server;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private MonitorProperties properties;
    private WeComAlertChannel channel;
    private final AtomicInteger responseStatus = new AtomicInteger(200);
    private final AtomicReference<String> responseBody = new AtomicReference<>("{\"errcode\":0,\"errmsg\":\"ok\"}");
    private final AtomicReference<String> requestBody = new AtomicReference<>();

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/send", this::handle);
        server.start();
        properties = new MonitorProperties();
        properties.getAlert().getWecom().setWebhook(webhookUrl());
        properties.getAlert().getWecom().setMinIntervalMs(0L);
        properties.getAlert().getWecom().setConnectTimeoutMs(1000);
        properties.getAlert().getWecom().setReadTimeoutMs(1000);
        channel = new WeComAlertChannel(properties, objectMapper);
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    @DisplayName("HTTP 200 且 errcode 为 0 时发送成功并带有 markdown 正文")
    void shouldSendMarkdownWhenWebhookSuccess() throws Exception {
        assertTrue(channel.isConfigured());

        AlertSendResult result = channel.send(message());

        assertEquals(AlertSendStatus.SENT, result.getStatus());
        assertEquals("告警群机器人", result.getTargetSummary());
        JsonNode body = objectMapper.readTree(requestBody.get());
        assertEquals("markdown", body.path("msgtype").asText());
        String content = body.path("markdown").path("content").asText();
        assertTrue(content.contains("队列水位过高"));
        assertTrue(content.contains("系统管理 · 任务中心聚合"));
        assertTrue(content.contains("http://localhost:8081/monitor/alerts"));
    }

    @Test
    @DisplayName("HTTP 非 200 时返回失败并带上状态码")
    void shouldFailWhenHttpStatusNot200() {
        responseStatus.set(500);
        responseBody.set("gateway error");

        AlertSendResult result = channel.send(message());

        assertEquals(AlertSendStatus.FAILED, result.getStatus());
        assertTrue(result.getMessage().contains("HTTP 500"));
    }

    @Test
    @DisplayName("企业微信业务错误码非 0 时返回失败")
    void shouldFailWhenErrcodeNotZero() {
        responseBody.set("{\"errcode\":45009,\"errmsg\":\"api freq out of limit\"}");

        AlertSendResult result = channel.send(message());

        assertEquals(AlertSendStatus.FAILED, result.getStatus());
        assertTrue(result.getMessage().contains("errcode=45009"));
        assertTrue(result.getMessage().contains("api freq out of limit"));
    }

    @Test
    @DisplayName("Webhook 未配置时返回跳过")
    void shouldSkipWhenWebhookMissing() {
        properties.getAlert().getWecom().setWebhook("");

        assertFalse(channel.isConfigured());
        AlertSendResult result = channel.send(message());

        assertEquals(AlertSendStatus.SKIPPED, result.getStatus());
        assertTrue(result.getMessage().contains("Webhook 未配置"));
    }

    @Test
    @DisplayName("失败信息不泄露 Webhook 中的 key")
    void shouldNotLeakWebhookKey() {
        properties.getAlert().getWecom().setWebhook(webhookUrl() + "?key=SECRET-KEY");
        responseStatus.set(500);
        responseBody.set("failed with SECRET-KEY");

        AlertSendResult result = channel.send(message());

        assertEquals(AlertSendStatus.FAILED, result.getStatus());
        assertFalse(result.getMessage().contains("SECRET-KEY"));
    }

    private void handle(HttpExchange exchange) throws IOException {
        requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
        byte[] bytes = responseBody.get().getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(responseStatus.get(), bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    private String webhookUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/send";
    }

    private AlertMessage message() {
        AlertMessage message = new AlertMessage();
        message.setAlertId(101L);
        message.setLevel("URGENT");
        message.setLevelLabel("紧急");
        message.setServiceName("pmhub-system");
        message.setServiceLabel("系统管理");
        message.setTargetName("任务中心聚合");
        message.setMetricName("队列水位过高");
        message.setCurrentValue("100%（50 / 50）");
        message.setThresholdValue("80%");
        message.setAdvice("检查任务执行情况");
        message.setOccurredAt(new Date());
        message.setConsoleUrl("http://localhost:8081/monitor/alerts");
        return message;
    }
}