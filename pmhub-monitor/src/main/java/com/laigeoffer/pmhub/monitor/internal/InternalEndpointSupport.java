package com.laigeoffer.pmhub.monitor.internal;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.web.client.HttpClientErrorException;

import java.util.regex.Pattern;

/**
 * 内部监控接口可用性判断。
 * <p>
 * 未接入公共监控组件的服务可能返回标准 404，也可能被全局异常处理包装成
 * {@code code=500, msg="404 NOT_FOUND"}。这两种情况都按“当前实例不支持该能力”处理。
 *
 * @author pmhub
 */
public final class InternalEndpointSupport {

    private static final Pattern ENDPOINT_MISSING_PATTERN = Pattern.compile(
            "404\\s*NOT_FOUND|NO HANDLER FOUND|NO STATIC RESOURCE|请求地址不存在|接口不存在",
            Pattern.CASE_INSENSITIVE);

    private InternalEndpointSupport() {
    }

    /**
     * 判断统一响应体是否表示接口不存在。
     */
    public static boolean isMissingResponse(JsonNode body) {
        if (body == null) {
            return false;
        }
        int code = body.path("code").asInt(-1);
        if (code == 404) {
            return true;
        }
        String message = body.path("msg").asText("");
        return message != null && ENDPOINT_MISSING_PATTERN.matcher(message).find();
    }

    /**
     * 判断请求异常是否由接口不存在导致。
     */
    public static boolean isMissingException(Exception exception) {
        if (exception instanceof HttpClientErrorException.NotFound) {
            return true;
        }
        String message = exception.getMessage();
        return message != null && ENDPOINT_MISSING_PATTERN.matcher(message).find();
    }
}
