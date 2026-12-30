package com.laigeoffer.pmhub.base.security.feign;

import com.laigeoffer.pmhub.base.core.constant.SecurityConstants;
import com.laigeoffer.pmhub.base.core.constant.TraceConstants;
import com.laigeoffer.pmhub.base.core.utils.ServletUtils;
import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import com.laigeoffer.pmhub.base.core.utils.ip.IpUtils;
import feign.RequestInterceptor;
import feign.RequestTemplate;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;

import javax.servlet.http.HttpServletRequest;
import java.util.Map;

/**
 * feign 请求拦截器
 *
 * @author canghe
 */
@Component
public class FeignRequestInterceptor implements RequestInterceptor {
    @Override
    public void apply(RequestTemplate requestTemplate) {
        // 定时任务、异步线程、MQ 消费线程里没有请求上下文，RequestContextHolder 是空的。
        // 这种情况下 ServletUtils.getRequest() 会直接 NPE（它没做判空），
        // 表现是后台任务调远程接口报
        // "Cannot invoke ServletRequestAttributes.getRequest() because ... is null"。
        //
        // 这类调用一般走 @InnerAuth 内部接口，身份识别靠 Feign 方法上显式声明的
        // from-source 请求头，不依赖这里转发用户信息；但链路标识仍要透传，
        // 异步线程的 MDC 已由 TaskDecorator 回填，所以先取 MDC，再兜底请求头。
        HttpServletRequest httpServletRequest = ServletUtils.getRequestAttributes() == null
                ? null : ServletUtils.getRequest();

        String traceId = MDC.get(TraceConstants.TRACE_ID_MDC_KEY);
        if (StringUtils.isEmpty(traceId) && httpServletRequest != null) {
            traceId = httpServletRequest.getHeader(TraceConstants.TRACE_ID_HEADER);
        }
        if (StringUtils.isNotEmpty(traceId)) {
            requestTemplate.header(TraceConstants.TRACE_ID_HEADER, traceId);
        }

        if (httpServletRequest == null) {
            return;
        }
        Map<String, String> headers = ServletUtils.getHeaders(httpServletRequest);
        // 传递用户信息请求头，防止丢失
        String userId = headers.get(SecurityConstants.DETAILS_USER_ID);
        if (StringUtils.isNotEmpty(userId)) {
            requestTemplate.header(SecurityConstants.DETAILS_USER_ID, userId);
        }
        String userKey = headers.get(SecurityConstants.USER_KEY);
        if (StringUtils.isNotEmpty(userKey)) {
            requestTemplate.header(SecurityConstants.USER_KEY, userKey);
        }
        String userName = headers.get(SecurityConstants.DETAILS_USERNAME);
        if (StringUtils.isNotEmpty(userName)) {
            requestTemplate.header(SecurityConstants.DETAILS_USERNAME, userName);
        }
        String authentication = headers.get(SecurityConstants.AUTHORIZATION_HEADER);
        if (StringUtils.isNotEmpty(authentication)) {
            requestTemplate.header(SecurityConstants.AUTHORIZATION_HEADER, authentication);
        }

        // 配置客户端IP
        requestTemplate.header("X-Forwarded-For", IpUtils.getIpAddr());
    }
}