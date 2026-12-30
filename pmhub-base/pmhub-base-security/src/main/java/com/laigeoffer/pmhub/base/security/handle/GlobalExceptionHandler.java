package com.laigeoffer.pmhub.base.security.handle;

import com.laigeoffer.pmhub.base.core.constant.HttpStatus;
import com.laigeoffer.pmhub.base.core.core.domain.AjaxResult;
import com.laigeoffer.pmhub.base.core.exception.DemoModeException;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.exception.auth.NotPermissionException;
import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import org.apache.commons.fileupload.FileUploadException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * 全局异常处理器
 *
 * @author canghe
 */
@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @Value("${spring.servlet.multipart.max-file-size:50MB}")
    private String maxFileSize;

    /**
     * 权限校验异常
     */
    @ExceptionHandler(NotPermissionException.class)
    public AjaxResult handleAccessDeniedException(NotPermissionException e, HttpServletRequest request) {
        String requestURI = request.getRequestURI();
        log.error("请求地址'{}',权限校验失败'{}'", requestURI, e.getMessage());
        return AjaxResult.error(HttpStatus.FORBIDDEN, "没有权限，请联系管理员授权");
    }

    /**
     * 请求方式不支持
     */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public AjaxResult handleHttpRequestMethodNotSupported(HttpRequestMethodNotSupportedException e,
                                                          HttpServletRequest request) {
        String requestURI = request.getRequestURI();
        log.error("请求地址'{}',不支持'{}'请求", requestURI, e.getMethod());
        return AjaxResult.error(e.getMessage());
    }

    /**
     * 业务异常
     */
    @ExceptionHandler(ServiceException.class)
    public AjaxResult handleServiceException(ServiceException e, HttpServletRequest request) {
        log.error(e.getMessage(), e);
        Integer code = e.getCode();
        return StringUtils.isNotNull(code) ? AjaxResult.error(code, e.getMessage()) : AjaxResult.error(e.getMessage());
    }

    /**
     * 拦截未知的运行时异常
     * <p>
     * 返回真实 HTTP 500：以前所有失败都是 HTTP 200 + body.code=500，
     * 前端确实好处理，但网关、SLB、APM 看到的错误率永远是 0，
     * 线上真的挂了监控也不告警。业务异常（ServiceException）仍保持 200，
     * 那是"预期内的失败"，不该计入服务端错误率。
     */
    @ExceptionHandler(RuntimeException.class)
    public AjaxResult handleRuntimeException(RuntimeException e, HttpServletRequest request,
                                             HttpServletResponse response) {
        String requestURI = request.getRequestURI();
        log.error("请求地址'{}',发生未知异常.", requestURI, e);
        response.setStatus(HttpStatus.ERROR);
        return AjaxResult.error("系统处理异常，请稍后重试或联系管理员");
    }

    /**
     * 系统异常
     */
    @ExceptionHandler(Exception.class)
    public AjaxResult handleException(Exception e, HttpServletRequest request,
                                      HttpServletResponse response) {
        String requestURI = request.getRequestURI();
        log.error("请求地址'{}',发生系统异常.", requestURI, e);
        response.setStatus(HttpStatus.ERROR);
        return AjaxResult.error("系统处理异常，请稍后重试或联系管理员");
    }

    /**
     * 参数类型不匹配，例如 pageSize=abc。
     * <p>
     * 原来落到 RuntimeException 分支，直接把 Spring 的原始信息回给前端：
     * "Failed to convert value of type 'java.lang.String' to required type 'int';
     * nested exception is java.lang.NumberFormatException..." —— 等于告诉攻击者
     * 用什么框架、哪个方法签名。这里只给参数名，细节进日志。
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public AjaxResult handleTypeMismatch(MethodArgumentTypeMismatchException e,
                                         HttpServletRequest request, HttpServletResponse response) {
        log.warn("请求地址'{}',参数'{}'类型不正确,原始值'{}'", request.getRequestURI(), e.getName(), e.getValue());
        response.setStatus(HttpStatus.BAD_REQUEST);
        return AjaxResult.error(HttpStatus.BAD_REQUEST, "参数「" + e.getName() + "」格式不正确");
    }

    /**
     * 请求体解析失败：空 body、JSON 语法错、类型对不上（如 pass="yes"）、数组传成对象。
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public AjaxResult handleMessageNotReadable(HttpMessageNotReadableException e,
                                               HttpServletRequest request, HttpServletResponse response) {
        log.warn("请求地址'{}',请求体解析失败: {}", request.getRequestURI(), e.getMessage());
        response.setStatus(HttpStatus.BAD_REQUEST);
        return AjaxResult.error(HttpStatus.BAD_REQUEST, "请求数据格式不正确，请检查后重试");
    }

    /**
     * 缺少必填的查询参数
     */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public AjaxResult handleMissingParameter(MissingServletRequestParameterException e,
                                             HttpServletRequest request, HttpServletResponse response) {
        log.warn("请求地址'{}',缺少必填参数'{}'", request.getRequestURI(), e.getParameterName());
        response.setStatus(HttpStatus.BAD_REQUEST);
        return AjaxResult.error(HttpStatus.BAD_REQUEST, "缺少必填参数「" + e.getParameterName() + "」");
    }

    /**
     * 上传文件超过限制。
     * <p>
     * 没这个处理器时用户看到的是
     * "Maximum upload size exceeded; nested exception is org.apache.tomcat.util.http.fileupload.impl..."
     */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public AjaxResult handleMaxUploadSize(MaxUploadSizeExceededException e,
                                          HttpServletRequest request, HttpServletResponse response) {
        log.warn("请求地址'{}',上传文件超过限制: {}", request.getRequestURI(), e.getMessage());
        response.setStatus(HttpStatus.BAD_REQUEST);
        return AjaxResult.error(HttpStatus.BAD_REQUEST,
                "文件大小超过限制，单个文件不能超过 " + maxFileSize);
    }

    /**
     * 上传组件解析失败时，返回可读的 400 JSON，而不是落到 500。
     */
    @ExceptionHandler(FileUploadException.class)
    public AjaxResult handleFileUploadException(Exception e, HttpServletRequest request,
                                                HttpServletResponse response) {
        log.warn("请求地址'{}',文件上传校验失败: {}", request.getRequestURI(), e.getMessage());
        response.setStatus(HttpStatus.BAD_REQUEST);
        String message = StringUtils.isNotBlank(e.getMessage()) ? e.getMessage() : "文件上传失败，请检查文件格式和内容";
        return AjaxResult.error(HttpStatus.BAD_REQUEST, message);
    }

    /**
     * 非 multipart 请求、缺少文件段等上传协议错误。
     * MaxUploadSizeExceededException 有更具体的处理器，不会进入这里。
     */
    @ExceptionHandler(MultipartException.class)
    public AjaxResult handleMultipartException(MultipartException e, HttpServletRequest request,
                                               HttpServletResponse response) {
        log.warn("请求地址'{}',上传请求解析失败: {}", request.getRequestURI(), e.getMessage());
        response.setStatus(HttpStatus.BAD_REQUEST);
        return AjaxResult.error(HttpStatus.BAD_REQUEST, "上传请求格式不正确，请选择文件后重试");
    }

    /**
     * 自定义验证异常
     */
    @ExceptionHandler(BindException.class)
    public AjaxResult handleBindException(BindException e) {
        log.error(e.getMessage(), e);
        String message = e.getAllErrors().get(0).getDefaultMessage();
        return AjaxResult.error(message);
    }

    /**
     * 自定义验证异常
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public Object handleMethodArgumentNotValidException(MethodArgumentNotValidException e) {
        log.error(e.getMessage(), e);
        String message = e.getBindingResult().getFieldError().getDefaultMessage();
        return AjaxResult.error(message);
    }

    /**
     * 演示模式异常
     */
    @ExceptionHandler(DemoModeException.class)
    public AjaxResult handleDemoModeException(DemoModeException e) {
        return AjaxResult.error("演示模式，不允许操作");
    }
}
