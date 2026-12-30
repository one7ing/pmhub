package com.laigeoffer.pmhub.auth.controller;

import com.laigeoffer.pmhub.auth.service.SysLoginService;
import com.laigeoffer.pmhub.base.core.annotation.RateLimiter;
import com.laigeoffer.pmhub.base.core.enums.LimitType;
import com.laigeoffer.pmhub.base.core.config.redis.RedisService;
import com.laigeoffer.pmhub.base.core.constant.Constants;
import com.laigeoffer.pmhub.base.core.core.domain.AjaxResult;
import com.laigeoffer.pmhub.base.core.core.domain.R;
import com.laigeoffer.pmhub.base.core.core.domain.model.LoginBody;
import com.laigeoffer.pmhub.base.core.core.domain.model.LoginUser;
import com.laigeoffer.pmhub.base.core.core.domain.model.RegisterBody;
import com.laigeoffer.pmhub.base.core.utils.JwtUtils;
import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import com.laigeoffer.pmhub.base.security.auth.AuthUtil;
import com.laigeoffer.pmhub.base.security.service.TokenService;
import com.laigeoffer.pmhub.base.security.utils.SecurityUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpServletRequest;

import static com.laigeoffer.pmhub.base.core.core.domain.AjaxResult.success;

/**
 * 登录验证
 *
 * @author canghe
 */
@RestController
public class LoginController {

    private static final Logger log = LoggerFactory.getLogger(LoginController.class);


    @Autowired
    private TokenService tokenService;

    @Autowired
    private SysLoginService sysLoginService;

    @Autowired
    private RedisService redisService;

    /**
     * 登录接口，因为登录接口无token，所以不走网关鉴权，且安全级别极高
     * 需要自定义Redis限流逻辑
     * 这里配置了双维度限流：
     * 1. IP 维度：60 秒内每 IP 仅允许访问 20 次
     * 2. 账号维度：60 秒内同一账号仅允许访问 10 次，触发后账号封禁 10 分钟（封禁期内直接拒绝，不再走限流逻辑）
     * @param form
     * @return
     */
    @RateLimiter(key = "rate_limit:login", time = 60, count = 20, limitType = LimitType.IP)
    @RateLimiter(key = "#form.username", time = 60, count = 10, limitType = LimitType.ACCOUNT)
    @PostMapping("login")
    public AjaxResult login(@RequestBody LoginBody form) {
        AjaxResult ajax = success();
        // 用户登录
        LoginUser userInfo = sysLoginService.login(form.getUsername(), form.getPassword());
        // 获取登录token
        String token = tokenService.createToken(userInfo);
        ajax.put(Constants.TOKEN, token);
        return ajax;
    }

    @DeleteMapping("logout")
    public R<?> logout(HttpServletRequest request) {
        String token = SecurityUtils.getToken(request);
        if (StringUtils.isNotEmpty(token)) {
            // 令牌可能是坏的：过期、被篡改、或者根本不是本系统签发的
            //（真实事故：浏览器里残留了别的应用的 Admin-Token，验签直接抛 SignatureException）。
            // 这种情况解不出用户名是正常的，但"退出登录"绝不能因此失败 ——
            // 用户点退出的目的就是清掉本地状态，这里报 500 会让人卡在页面上出不去，
            // 只能手动清 cookie 才能恢复。
            String username = null;
            try {
                username = JwtUtils.getUserName(token);
            } catch (Exception e) {
                log.warn("退出登录时令牌无法解析，跳过退出日志记录。原因:{}", e.getMessage());
            }
            // 删除用户缓存记录（key 直接用 token 拼，不依赖能否解析出用户名）
            AuthUtil.logoutByToken(token);
            // 记录用户退出日志（拿不到用户名就不记，避免写入一条空记录）
            if (StringUtils.isNotEmpty(username)) {
                sysLoginService.logout(username);
            }
        }
        return R.ok();
    }

    @PostMapping("refresh")
    public R<?> refresh(HttpServletRequest request) {
        LoginUser loginUser = tokenService.getLoginUser(request);
        if (StringUtils.isNotNull(loginUser)) {
            // 刷新令牌有效期
            tokenService.refreshToken(loginUser);
            return R.ok();
        }
        return R.ok();
    }

    @PostMapping("register")
    public R<?> register(@RequestBody RegisterBody registerBody) {
        // 用户注册
        sysLoginService.register(registerBody.getUsername(), registerBody.getPassword());
        return R.ok();
    }


    /**
     * 刷新 redis
     * @return
     */
    @PostMapping("refreshRedis")
    public R<?> refreshRedis() {
        redisService.flushAll();
        return R.ok();
    }

    @RateLimiter(key = "limitTest", time = 10, count = 2, limitType = LimitType.IP)
    @PostMapping(value = "/limitTest")
    public Long limitTest() {
        System.out.println("limitTest");
        return 1L;
    }

}