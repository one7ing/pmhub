package com.laigeoffer.pmhub.base.security.handle;

import com.laigeoffer.pmhub.base.core.constant.HttpStatus;
import com.laigeoffer.pmhub.base.core.core.domain.AjaxResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.web.servlet.error.ErrorController;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.RequestDispatcher;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * 统一的错误响应（404 / 405 / 容器层错误）。
 * <p>
 * 没有这个类时，请求一个不存在的地址返回的是 Spring Boot 的默认结构：
 * <pre>{"timestamp":"...","status":404,"error":"Not Found","path":"..."}</pre>
 * 和全站的 {@code {code,msg}} 完全不是一回事，前端拦截器拦不到，只能弹一个空白错误。
 * <p>
 * 这里替换掉默认的 BasicErrorController（它带 @ConditionalOnMissingBean(ErrorController.class)），
 * 保持结构一致，同时保留真实 HTTP 状态码——404 就该是 404，监控才数得准。
 *
 * @author pmhub
 */
@RestController
public class UnifiedErrorController implements ErrorController {

    private static final Logger log = LoggerFactory.getLogger(UnifiedErrorController.class);

    @RequestMapping("${server.error.path:${error.path:/error}}")
    public AjaxResult handle(HttpServletRequest request, HttpServletResponse response) {
        Object codeAttr = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        int status = codeAttr instanceof Integer ? (Integer) codeAttr : HttpStatus.ERROR;
        String uri = String.valueOf(request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI));

        // 容器层的异常不会进 GlobalExceptionHandler，只能从这里拿到
        Object ex = request.getAttribute(RequestDispatcher.ERROR_EXCEPTION);
        if (ex instanceof Throwable) {
            log.error("请求地址'{}'由容器直接返回错误", uri, (Throwable) ex);
        } else {
            log.warn("请求地址'{}'返回状态码 {}", uri, status);
        }

        response.setStatus(status);
        if (status == HttpStatus.NOT_FOUND) {
            return AjaxResult.error(status, "请求的地址不存在");
        }
        if (status == HttpStatus.BAD_REQUEST) {
            return AjaxResult.error(status, "请求参数不正确");
        }
        if (status == HttpStatus.UNAUTHORIZED) {
            return AjaxResult.error(status, "登录状态已失效，请重新登录");
        }
        if (status == HttpStatus.FORBIDDEN) {
            return AjaxResult.error(status, "没有权限访问该资源");
        }
        if (status == 405) {
            return AjaxResult.error(status, "请求方式不支持");
        }
        return AjaxResult.error(status, "系统处理异常，请稍后重试或联系管理员");
    }
}
