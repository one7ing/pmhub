package com.laigeoffer.pmhub.auth.service;

import com.laigeoffer.pmhub.base.core.config.redis.RedisService;
import com.laigeoffer.pmhub.base.core.constant.CacheConstants;
import com.laigeoffer.pmhub.base.core.constant.Constants;
import com.laigeoffer.pmhub.base.core.core.domain.entity.SysUser;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.security.utils.SecurityUtils;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import java.util.concurrent.TimeUnit;

/**
 * 登录密码方法
 *
 * @author canghe
 */
@Component
public class SysPasswordService {
    @Autowired
    private RedisService redisService;

    /**
     * 密码最大错误次数(从 Nacos 配置读取:user.password.maxRetryCount,改配置不重启生效)
     */
    @Value("${user.password.maxRetryCount:5}")
    private int maxRetryCount;

    /**
     * 账号锁定时间(分钟)(从 Nacos 配置读取:user.password.lockTime)
     */
    @Value("${user.password.lockTime:10}")
    private int lockTime;

    @Autowired
    private SysRecordLogService recordLogService;

    @Autowired
    private MeterRegistry meterRegistry;

    /**
     * 登录失败次数。持续上涨意味着有人在做密码爆破，
     * 这个指标比"账号被锁了"更早暴露问题。
     */
    private Counter loginFailureCounter;

    /**
     * 账号被锁定次数。和失败次数分开看：
     * 失败多但锁定少，说明是零星输错；
     * 两者一起涨，说明是脚本在撞库。
     */
    private Counter accountLockedCounter;

    @PostConstruct
    public void initMetrics() {
        this.loginFailureCounter = Counter.builder("pmhub.login.failure")
                .description("登录密码校验失败次数")
                .register(meterRegistry);
        this.accountLockedCounter = Counter.builder("pmhub.login.locked")
                .description("账号因连续输错被锁定次数")
                .register(meterRegistry);
    }

    /**
     * 登录账户密码错误次数缓存键名
     *
     * @param username 用户名
     * @return 缓存键key
     */
    private String getCacheKey(String username)
    {
        return CacheConstants.PWD_ERR_CNT_KEY + username;
    }

    public void validate(SysUser user, String password)
    {
        String username = user.getUserName();

        Integer retryCount = redisService.getCacheObject(getCacheKey(username));

        if (retryCount == null)
        {
            retryCount = 0;
        }

        if (retryCount >= Integer.valueOf(maxRetryCount).intValue())
        {
            if (accountLockedCounter != null) {
                accountLockedCounter.increment();
            }
            String errMsg = String.format("密码输入错误%s次，帐户锁定%s分钟", maxRetryCount, lockTime);
            recordLogService.recordLogininfor(username, Constants.LOGIN_FAIL,errMsg);
            throw new ServiceException(errMsg);
        }

        if (!matches(user, password))
        {
            retryCount = retryCount + 1;
            if (loginFailureCounter != null) {
                loginFailureCounter.increment();
            }
            recordLogService.recordLogininfor(username, Constants.LOGIN_FAIL, String.format("密码输入错误%s次", retryCount));
            redisService.setCacheObject(getCacheKey(username), retryCount, lockTime, TimeUnit.MINUTES);
            throw new ServiceException("用户不存在/密码错误");
        }
        else
        {
            clearLoginRecordCache(username);
        }
    }

    public boolean matches(SysUser user, String rawPassword)
    {
        return SecurityUtils.matchesPassword(rawPassword, user.getPassword());
    }

    public void clearLoginRecordCache(String loginName)
    {
        if (redisService.hasKey(getCacheKey(loginName)))
        {
            redisService.deleteObject(getCacheKey(loginName));
        }
    }
}
