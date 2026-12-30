package com.laigeoffer.pmhub.monitor.internal;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link InternalEndpointSupport} 单元测试。
 */
class InternalEndpointSupportTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void shouldRecognizeStandardNotFoundResponse() throws Exception {
        JsonNode body = objectMapper.readTree("{\"code\":404,\"msg\":\"not found\"}");

        assertTrue(InternalEndpointSupport.isMissingResponse(body));
    }

    @Test
    void shouldRecognizeGatewayWrappedNotFoundResponse() throws Exception {
        JsonNode body = objectMapper.readTree("{\"code\":500,\"msg\":\"404 NOT_FOUND\"}");

        assertTrue(InternalEndpointSupport.isMissingResponse(body));
    }

    @Test
    void shouldNotHideBusinessError() throws Exception {
        JsonNode body = objectMapper.readTree("{\"code\":500,\"msg\":\"数据库查询失败\"}");

        assertFalse(InternalEndpointSupport.isMissingResponse(body));
    }

    @Test
    void shouldRecognizeNotFoundHttpException() {
        assertTrue(InternalEndpointSupport.isMissingException(
                HttpClientErrorException.create(HttpStatus.NOT_FOUND, "Not Found", null, null, null)));
    }

    @Test
    void shouldNotRecognizeOtherException() {
        assertFalse(InternalEndpointSupport.isMissingException(new IllegalStateException("timeout")));
    }
}
