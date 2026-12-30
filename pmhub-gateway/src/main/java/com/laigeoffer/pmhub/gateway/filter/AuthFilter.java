package com.laigeoffer.pmhub.gateway.filter;

import com.laigeoffer.pmhub.base.core.config.redis.RedisService;
import com.laigeoffer.pmhub.base.core.constant.CacheConstants;
import com.laigeoffer.pmhub.base.core.constant.HttpStatus;
import com.laigeoffer.pmhub.base.core.constant.SecurityConstants;
import com.laigeoffer.pmhub.base.core.constant.TokenConstants;
import com.laigeoffer.pmhub.base.core.utils.JwtUtils;
import com.laigeoffer.pmhub.base.core.utils.ServletUtils;
import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import com.laigeoffer.pmhub.gateway.config.properties.IgnoreWhiteProperties;
import io.jsonwebtoken.Claims;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.util.HashMap;
import java.util.Map;

/**
 * 网关鉴权
 *
 * @author canghe
 */
@Component
public class AuthFilter implements GlobalFilter, Ordered {
    private static final Logger log = LoggerFactory.getLogger(AuthFilter.class);

    private static final String BEGIN_VISIT_TIME = "begin_visit_time";//开始访问时间

    // 排除过滤的 uri 地址，nacos自行添加
    @Autowired
    private IgnoreWhiteProperties ignoreWhite;

    @Autowired
    private RedisService redisService;


    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        ServerHttpRequest.Builder mutate = request.mutate();

        String url = request.getURI().getPath();
        // 跳过不需要验证的路径
        if (StringUtils.matches(url, ignoreWhite.getWhites())) {
            return chain.filter(exchange);
        }
        //token验证
        String token = getToken(request);
        if (StringUtils.isEmpty(token)) {
            return unauthorizedResponse(exchange, "令牌不能为空");
        }
        // JwtUtils.parseToken 内部没有兜住异常：令牌被篡改、密钥不一致、或者根本不是本系统签发的，
        // JJWT 会直接抛 SignatureException / MalformedJwtException（都是 RuntimeException）。
        // 如果不管，异常会冒到 GatewayExceptionHandler 变成 500 "内部服务器错误"；
        // 而前端只认 401：收到 401 才会清掉本地 token 并弹"重新登录"，收到 500 只会弹个红 toast，
        // 结果是用户带着这个坏 token 怎么刷新都进不去系统。
        // 所以这里必须自己接住，统一按"未登录"处理。
        Claims claims;
        try {
            claims = JwtUtils.parseToken(token);
        } catch (Exception e) {
            log.warn("[鉴权]令牌验签失败，按未登录处理。路径:{} 原因:{}", url, e.getMessage());
            return unauthorizedResponse(exchange, "登录状态已失效，请重新登录");
        }
        if (claims == null) {
            return unauthorizedResponse(exchange, "令牌已过期或验证不正确！");
        }
        String userkey = JwtUtils.getUserKey(claims);
        boolean islogin = redisService.hasKey(getTokenKey(userkey));
        if (!islogin) {
            return unauthorizedResponse(exchange, "登录状态已过期");
        }
        String userid = JwtUtils.getUserId(claims);
        String username = JwtUtils.getUserName(claims);
        if (StringUtils.isEmpty(userid) || StringUtils.isEmpty(username)) {
            return unauthorizedResponse(exchange, "令牌验证失败");
        }

        // 设置用户信息到请求
        addHeader(mutate, SecurityConstants.USER_KEY, userkey);
        addHeader(mutate, SecurityConstants.DETAILS_USER_ID, userid);
        addHeader(mutate, SecurityConstants.DETAILS_USERNAME, username);
        // 内部请求来源参数清除（防止网关携带内部请求标识，造成系统安全风险）
        removeHeader(mutate, SecurityConstants.FROM_SOURCE);

        //记录来的时间
        exchange.getAttributes().put(BEGIN_VISIT_TIME, System.currentTimeMillis());
        // 统一鉴权核心:把组装好用户头(USER_KEY/USER_ID/USERNAME)的请求真正传给下游服务
        // 放行请求后异步统计耗时,不阻塞主线程
        return chain.filter(exchange.mutate().request(mutate.build()).build())
                .then(Mono.fromRunnable(() -> {
                    try {
                        //记录日志
                        Long beginTime = exchange.getAttribute(BEGIN_VISIT_TIME);
                        if (beginTime != null) {
                            URI uri = exchange.getRequest().getURI();
                            Map<String, Object> logData = new HashMap<>();
                            Object traceId = exchange.getAttribute(TraceIdGlobalFilter.TRACE_ID_ATTR);
                            logData.put("traceId", traceId == null ? "" : traceId);
                            logData.put("host", uri.getHost());
                            logData.put("port", uri.getPort());
                            logData.put("path", uri.getPath());
                            logData.put("query", uri.getRawQuery());
                            long cost = System.currentTimeMillis() - beginTime;
                            logData.put("duration", cost + "ms");
                            // 慢接口分级日志:>3s ERROR、>1s WARN、其余 INFO(INFO 级在 Admin 日志页可见)
                            if (cost > 3000) {
                                log.error("慢接口(>3s): {}", logData);
                            } else if (cost > 1000) {
                                log.warn("慢接口(>1s): {}", logData);
                            } else {
                                log.info("访问接口信息:{}", logData);
                            }
                        }
                    } catch (Exception e) {
                        log.error("记录访问日志异常：", e);
                    }
                }));
    }

    private void addHeader(ServerHttpRequest.Builder mutate, String name, Object value) {
        if (value == null) {
            return;
        }
        String valueStr = value.toString();
        String valueEncode = ServletUtils.urlEncode(valueStr);
        mutate.header(name, valueEncode);
    }

    private void removeHeader(ServerHttpRequest.Builder mutate, String name) {
        // 注意:不能调用 .build(),否则会生成一个新请求对象并丢弃这里的修改
        mutate.headers(httpHeaders -> httpHeaders.remove(name));
    }

    private Mono<Void> unauthorizedResponse(ServerWebExchange exchange, String msg) {
        log.error("[鉴权异常处理]请求路径:{}", exchange.getRequest().getPath());
        return ServletUtils.webFluxResponseWriter(exchange.getResponse(), msg, HttpStatus.UNAUTHORIZED);
    }

    /**
     * 获取缓存key
     */
    private String getTokenKey(String token) {
        return CacheConstants.LOGIN_TOKEN_KEY + token;
    }

    /**
     * 获取请求token
     */
    private String getToken(ServerHttpRequest request) {
        String token = request.getHeaders().getFirst(TokenConstants.AUTHENTICATION);
        // 如果前端设置了令牌前缀，则裁剪掉前缀
        if (StringUtils.isNotEmpty(token) && token.startsWith(TokenConstants.PREFIX)) {
            token = token.replaceFirst(TokenConstants.PREFIX, StringUtils.EMPTY);
        }
        return token;
    }

    @Override
    public int getOrder() {
        return -200;
    }




}