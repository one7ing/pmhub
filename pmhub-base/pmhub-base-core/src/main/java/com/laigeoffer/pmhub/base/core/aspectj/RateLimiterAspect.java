package com.laigeoffer.pmhub.base.core.aspectj;

import com.laigeoffer.pmhub.base.core.annotation.RateLimiter;
import com.laigeoffer.pmhub.base.core.constant.CacheConstants;
import com.laigeoffer.pmhub.base.core.enums.LimitType;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.utils.ServletUtils;
import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import com.laigeoffer.pmhub.base.core.utils.ip.IpUtils;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.aspectj.lang.annotation.Pointcut;
import org.aspectj.lang.reflect.MethodSignature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.expression.Expression;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 限流处理
 *
 * <p>支持一个方法上重复标注多个 {@link RateLimiter}（DEFAULT / IP / ACCOUNT 三种维度可叠加）。</p>
 *
 * <p>执行流程：</p>
 * <ol>
 *     <li><b>账号封禁前置检查</b>：若该方法配置了 ACCOUNT 维度限流，先解析账号并查询封禁 key
 *         （{@link CacheConstants#ACCOUNT_LOCK_KEY}），命中则直接拒绝，<b>不再进入任何限流逻辑</b>；</li>
 *     <li><b>逐条执行限流</b>：按注解顺序依次执行 Lua 原子计数，任一条超阈值即拦截；</li>
 *     <li><b>封禁升级</b>：ACCOUNT 维度触发限流时，额外写入封禁 key（默认 10 分钟），
 *         封禁期内后续请求在第 1 步被直接拦截。</li>
 * </ol>
 *
 * @author canghe
 */
@Aspect
@Component
public class RateLimiterAspect {
    private static final Logger log = LoggerFactory.getLogger(RateLimiterAspect.class);

    private RedisTemplate<Object, Object> redisTemplate;

    private RedisScript<Long> limitScript;

    /**
     * SpEL 表达式解析（与 DistributedLockAspect 一致，用于 ACCOUNT 维度从方法参数解析账号标识）
     */
    private final SpelExpressionParser spelExpressionParser = new SpelExpressionParser();

    /**
     * 方法参数名发现器（优先反射参数名，回退到字节码调试信息）
     */
    private final DefaultParameterNameDiscoverer nameDiscoverer = new DefaultParameterNameDiscoverer();

    @Autowired
    public void setRedisTemplate1(RedisTemplate<Object, Object> redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @Autowired
    public void setLimitScript(RedisScript<Long> limitScript) {
        this.limitScript = limitScript;
    }

    /**
     * 切点必须同时匹配 {@link com.laigeoffer.pmhub.base.core.annotation.RateLimiters} 容器。
     * <p>
     * {@code @RateLimiter} 是 @Repeatable 的，一个方法上标两个时 javac 只把<b>容器注解</b>
     * 写进字节码。Spring AOP 用 AnnotationUtils 匹配 @annotation 时不会递归进容器的 value 数组，
     * 只写 @RateLimiter 的切点永远匹配不到这类方法——表现为切面完全不执行、限流形同虚设。
     * 一个方法只标一个 @RateLimiter 时才是直接的 @RateLimiter，所以两个都要写。
     */
    @Pointcut("@annotation(com.laigeoffer.pmhub.base.core.annotation.RateLimiter)"
            + " || @annotation(com.laigeoffer.pmhub.base.core.annotation.RateLimiters)")
    public void rateLimiterPointcut() {
    }

    @Before("rateLimiterPointcut()")
    public void doBefore(JoinPoint point) throws Throwable {
        MethodSignature signature = (MethodSignature) point.getSignature();
        Method method = signature.getMethod();
        // 兼容 @Repeatable：方法上标注多个 @RateLimiter 时全部取出
        RateLimiter[] rateLimiters = method.getAnnotationsByType(RateLimiter.class);
        if (rateLimiters.length == 0) {
            return;
        }

        // ① 账号封禁前置检查：命中直接返回，不进入限流逻辑
        String accountId = resolveAccountId(rateLimiters, point, method);
        if (StringUtils.isNotBlank(accountId)) {
            String lockKey = CacheConstants.ACCOUNT_LOCK_KEY + accountId;
            try {
                if (Boolean.TRUE.equals(redisTemplate.hasKey(lockKey))) {
                    Long remainSeconds = redisTemplate.getExpire(lockKey);
                    long remainMinutes = remainSeconds == null ? 0 : Math.max(1, (remainSeconds + 59) / 60);
                    log.warn("账号封禁拦截: account={}, 剩余封禁约{}分钟, 直接拒绝, 不进入限流逻辑", accountId, remainMinutes);
                    throw new ServiceException("账号已被锁定，请约 " + remainMinutes + " 分钟后重试");
                }
            } catch (ServiceException e) {
                throw e;
            } catch (Exception e) {
                throw new RuntimeException("服务器限流异常，请稍候再试");
            }
        }

        // ② 逐条执行限流（DEFAULT / IP / ACCOUNT 维度可叠加）
        for (RateLimiter rateLimiter : rateLimiters) {
            int time = rateLimiter.time();
            int count = rateLimiter.count();
            String combineKey = getCombineKey(rateLimiter, method, accountId);
            if (combineKey == null) {
                // ACCOUNT 维度账号无法解析时降级跳过（IP/DEFAULT 维度仍生效），避免误伤正常请求
                continue;
            }
            List<Object> keys = Collections.singletonList(combineKey);
            try {
                Long number = redisTemplate.execute(limitScript, keys, count, time);
                if (StringUtils.isNull(number) || number.intValue() > count) {
                    if (rateLimiter.limitType() == LimitType.ACCOUNT && StringUtils.isNotBlank(accountId)) {
                        // 封禁升级：账号维度触发限流 → 写入封禁 key，封禁期内后续请求直接被前置检查拦截
                        redisTemplate.opsForValue().set(CacheConstants.ACCOUNT_LOCK_KEY + accountId,
                                String.valueOf(System.currentTimeMillis()), rateLimiter.lockTime(), TimeUnit.MINUTES);
                        log.warn("账号限流触发封禁: account={}, 封禁{}分钟, key={}, 当前次数={}, 阈值={}次/{}s",
                                accountId, rateLimiter.lockTime(), combineKey, number, count, time);
                        throw new ServiceException("登录尝试过于频繁，账号已被锁定 " + rateLimiter.lockTime() + " 分钟");
                    }
                    // 限流命中:WARN 记录 key 与当前计数,方便在 Admin 日志里看"拦截现场"
                    log.warn("限流拦截: key={}, 当前次数={}, 阈值={}次/{}s", combineKey, number, count, time);
                    throw new ServiceException("访问过于频繁，请稍候再试");
                }
                log.info("限制请求'{}',当前请求'{}',缓存key'{}'", count, number.intValue(), combineKey);
            } catch (ServiceException e) {
                throw e;
            } catch (Exception e) {
                throw new RuntimeException("服务器限流异常，请稍候再试");
            }
        }
    }

    /**
     * 组装限流 key
     *
     * @param rateLimiter 限流注解
     * @param method      目标方法（用于拼接类名.方法名，区分不同接口的计数）
     * @param accountId   ACCOUNT 维度已解析的账号标识（其他维度传 null）
     * @return 限流 key；ACCOUNT 维度账号无法解析时返回 null（调用方降级跳过）
     */
    public String getCombineKey(RateLimiter rateLimiter, Method method, String accountId) {
        StringBuffer stringBuffer = new StringBuffer(rateLimiter.key());
        if (rateLimiter.limitType() == LimitType.IP) {
            stringBuffer.append(IpUtils.getIpAddr(ServletUtils.getRequest())).append("-");
        } else if (rateLimiter.limitType() == LimitType.ACCOUNT) {
            if (StringUtils.isBlank(accountId)) {
                return null;
            }
            // key 为 SpEL 表达式，解析结果统一归一到账号限流命名空间
            stringBuffer = new StringBuffer(CacheConstants.RATE_LIMIT_KEY + "account:" + accountId + "-");
        }
        Class<?> targetClass = method.getDeclaringClass();
        stringBuffer.append(targetClass.getName()).append("-").append(method.getName());
        return stringBuffer.toString();
    }

    /**
     * 解析账号标识（仅当方法配置了 ACCOUNT 维度限流时才需要）
     *
     * <p>解析顺序：</p>
     * <ol>
     *     <li>SpEL：key 配置形如 "#form.username"，基于方法参数名求值；</li>
     *     <li>降级：反射扫描方法参数中第一个提供 {@code getUsername()} 的对象（兼容参数名缺失场景）。</li>
     * </ol>
     *
     * @return 账号标识；无法解析时返回 null（该维度降级跳过）
     */
    private String resolveAccountId(RateLimiter[] rateLimiters, JoinPoint point, Method method) {
        for (RateLimiter rateLimiter : rateLimiters) {
            if (rateLimiter.limitType() == LimitType.ACCOUNT) {
                String accountId = resolveAccountBySpEl(rateLimiter.key(), point, method);
                if (StringUtils.isNotBlank(accountId)) {
                    return accountId;
                }
                accountId = resolveAccountByReflect(point);
                if (StringUtils.isNotBlank(accountId)) {
                    log.warn("账号限流 SpEL 解析失败, 已降级反射获取账号: key={}, account={}", rateLimiter.key(), accountId);
                    return accountId;
                }
                return null;
            }
        }
        return null;
    }

    /**
     * SpEL 方式解析账号（key 形如 "#form.username"）
     */
    private String resolveAccountBySpEl(String key, JoinPoint point, Method method) {
        if (StringUtils.isBlank(key) || !key.contains("#")) {
            return null;
        }
        try {
            Object[] args = point.getArgs();
            String[] paramNames = nameDiscoverer.getParameterNames(method);
            if (paramNames != null && paramNames.length == args.length) {
                StandardEvaluationContext context = new StandardEvaluationContext();
                for (int i = 0; i < args.length; i++) {
                    context.setVariable(paramNames[i], args[i]);
                }
                Expression expression = spelExpressionParser.parseExpression(key);
                Object value = expression.getValue(context);
                if (value != null) {
                    return value.toString();
                }
            }
        } catch (Exception e) {
            log.warn("账号限流 SpEL 解析异常: key={}", key, e);
        }
        return null;
    }

    /**
     * 反射方式解析账号（查找第一个提供 {@code getUsername()} 的方法参数）
     */
    private String resolveAccountByReflect(JoinPoint point) {
        for (Object arg : point.getArgs()) {
            if (arg == null) {
                continue;
            }
            try {
                Method usernameMethod = arg.getClass().getMethod("getUsername");
                Object value = usernameMethod.invoke(arg);
                if (value != null) {
                    return value.toString();
                }
            } catch (Exception ignored) {
            }
        }
        return null;
    }
}
