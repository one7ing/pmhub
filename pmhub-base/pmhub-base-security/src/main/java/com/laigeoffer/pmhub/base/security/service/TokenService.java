package com.laigeoffer.pmhub.base.security.service;

import com.alibaba.fastjson2.JSONObject;
import com.laigeoffer.pmhub.base.core.config.redis.RedisService;
import com.laigeoffer.pmhub.base.core.constant.CacheConstants;
import com.laigeoffer.pmhub.base.core.constant.Constants;
import com.laigeoffer.pmhub.base.core.constant.SecurityConstants;
import com.laigeoffer.pmhub.base.core.core.domain.model.LoginUser;
import com.laigeoffer.pmhub.base.core.utils.JwtUtils;
import com.laigeoffer.pmhub.base.core.utils.ServletUtils;
import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import com.laigeoffer.pmhub.base.core.utils.ip.AddressUtils;
import com.laigeoffer.pmhub.base.core.utils.ip.IpUtils;
import com.laigeoffer.pmhub.base.core.utils.uuid.IdUtils;
import eu.bitwalker.useragentutils.UserAgent;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import org.apache.commons.codec.binary.Base64;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import javax.servlet.http.HttpServletRequest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

/**
 * token验证处理
 *
 * @author canghe
 */
@Component
public class TokenService {
    private static final Logger log = LoggerFactory.getLogger(TokenService.class);
    protected static final long MILLIS_SECOND = 1000;
    protected static final long MILLIS_MINUTE = 60 * MILLIS_SECOND;
    private static final Long MILLIS_MINUTE_TEN = 20 * 60 * 1000L;

    private final static String ACCESS_TOKEN = CacheConstants.LOGIN_TOKEN_KEY;

    // 令牌自定义标识
    @Value("${token.header}")
    private String header;
    // 令牌秘钥
    @Value("${token.secret}")
    private String secret;
    // 令牌有效期（默认30分钟）
    @Value("${token.expireTime}")
    private int expireTime;
    @Autowired
    private RedisService redisService;

    /**
     * 生成SecretKey
     *
     * @param secret
     * @return
     */
    private static SecretKey generateKey(String secret) {
        byte[] encodedKey = Base64.decodeBase64(secret);
        return new SecretKeySpec(encodedKey, 0, encodedKey.length, "HmacSHA256");
    }

    /**
     * 获取用户身份信息
     *
     * @return 用户信息
     */
    public LoginUser getLoginUser(HttpServletRequest request) {
        // 获取请求携带的令牌
        String token = getToken(request);
        if (StringUtils.isNotEmpty(token)) {
            try {
                Claims claims = parseToken(token);
                // 解析对应的权限以及用户信息
                String uuid = (String) claims.get(Constants.LOGIN_USER_KEY);
                String userKey = getTokenKey(uuid);
                LoginUser user = redisService.getCacheObject(userKey);
                return user;
            } catch (Exception e) {
            }
        }
        return null;
    }


    /**
     * 获取用户身份信息
     *
     * @return 用户信息
     */
    public LoginUser getLoginUser(String token)
    {
        LoginUser user = null;
        try
        {
            if (StringUtils.isNotEmpty(token))
            {
                String userkey = JwtUtils.getUserKey(token);
                JSONObject jsonObject = redisService.getCacheObject(getTokenKey(userkey));
                user = jsonObject.toJavaObject(LoginUser.class);
                return user;
            }
        }
        catch (Exception e)
        {
            log.error("获取用户信息异常'{}'", e.getMessage());
        }
        return user;
    }


    /**
     * 设置用户身份信息
     */
    public void setLoginUser(LoginUser loginUser) {
        if (StringUtils.isNotNull(loginUser) && StringUtils.isNotEmpty(loginUser.getToken())) {
            refreshToken(loginUser);
        }
    }

    /**
     * 删除用户身份信息
     */
    public void delLoginUser(String token) {
        if (StringUtils.isNotEmpty(token)) {
            String userKey = getTokenKey(token);
            redisService.deleteObject(userKey);
        }
    }

    /**
     * 创建令牌
     */
    public String createToken(LoginUser loginUser)
    {
        String token = IdUtils.fastUUID();
        Long userId = loginUser.getUser().getUserId();
        String userName = loginUser.getUser().getUserName();
        loginUser.setToken(token);
        loginUser.setUserId(userId);
        loginUser.setUsername(userName);
        loginUser.setIpaddr(IpUtils.getIpAddr());
        refreshToken(loginUser);

        // Jwt存储信息
        Map<String, Object> claimsMap = new HashMap<String, Object>();
        claimsMap.put(SecurityConstants.USER_KEY, token);
        claimsMap.put(SecurityConstants.DETAILS_USER_ID, userId);
        claimsMap.put(SecurityConstants.DETAILS_USERNAME, userName);

        // 接口返回信息
        return JwtUtils.createToken(claimsMap);
    }


    /**
     * 创建长效令牌
     *
     * @param loginUser 用户信息
     * @return 令牌
     */
    public String createLongTimeToken(LoginUser loginUser) {
        String token = IdUtils.fastUUID();
        loginUser.setToken(token);

        setUserAgent(loginUser);
        refreshLongToken(loginUser);

        Map<String, Object> claims = new HashMap<>();
        claims.put(Constants.LOGIN_USER_KEY, token);
        return createLongTimeToken(claims);
    }

    /**
     * 验证令牌有效期，相差不足20分钟，自动刷新缓存
     *
     * @param loginUser
     * @return 令牌
     */
    public void verifyToken(LoginUser loginUser) {
        long expireTime = loginUser.getExpireTime();
        long currentTime = System.currentTimeMillis();
        if (expireTime - currentTime <= MILLIS_MINUTE_TEN) {
            refreshToken(loginUser);
        }
    }

    /**
     * 刷新令牌有效期
     *
     * @param loginUser 登录信息
     */
    public void refreshToken(LoginUser loginUser) {
        loginUser.setLoginTime(System.currentTimeMillis());
        loginUser.setExpireTime(loginUser.getLoginTime() + expireTime * MILLIS_MINUTE);
        // 根据uuid将loginUser缓存
        String userKey = getTokenKey(loginUser.getToken());
        redisService.setCacheObject(userKey, loginUser, expireTime, TimeUnit.MINUTES);
    }

    /**
     * 刷新长效令牌有效期
     *
     * @param loginUser 登录信息
     */
    public void refreshLongToken(LoginUser loginUser) {
        loginUser.setLoginTime(System.currentTimeMillis());
        loginUser.setExpireTime(loginUser.getLoginTime() + (7 * 1440 * MILLIS_MINUTE));
        // 根据uuid将loginUser缓存
        String userKey = getTokenKey(loginUser.getToken());
        redisService.setCacheObject(userKey, loginUser, 7 * 1440, TimeUnit.MINUTES);
    }


    /**
     * 更新用户token信息
     *
     * @param loginUser 登录信息
     */
    public void updateToken(LoginUser loginUser) {
        // 单个用户刷新复用批量实现，避免重复编写扫描逻辑
        if (loginUser == null) {
            return;
        }
        updateTokens(Collections.singletonList(loginUser));
    }

    /**
     * 批量更新多个用户的 token 信息。
     * <p>
     * 原实现按用户逐个扫描全部 login_tokens:* 并逐 key 读取，角色下有 N 个用户时会放大 N 倍 Redis 往返；
     * 这里只扫描一次 token 集合，再按 userId 分发刷新对应登录态。
     *
     * @param loginUsers 需要刷新的登录用户列表
     */
    public void updateTokens(List<LoginUser> loginUsers) {
        // 空列表直接返回，避免无意义的 Redis 扫描
        if (loginUsers == null || loginUsers.isEmpty()) {
            return;
        }
        // 按 userId 建索引，忽略无效用户，后续扫描 token 时 O(1) 匹配
        Map<Long, LoginUser> userMap = new HashMap<>();
        for (LoginUser loginUser : loginUsers) {
            if (loginUser != null && loginUser.getUserId() != null) {
                userMap.put(loginUser.getUserId(), loginUser);
            }
        }
        // 没有任何有效用户时无需访问 Redis
        if (userMap.isEmpty()) {
            return;
        }
        // 只扫描一次全部登录 token，避免每个用户重复 keys + 逐 key GET
        Map<String, Object> tokensMap = redisService.getCacheKv("login_tokens:*");
        // 收集匹配到的 (token, loginUser) 对，扫描结束后统一写回
        Map<String, LoginUser> matchedTokens = new HashMap<>();
        tokensMap.forEach((key, value) -> {
            // 跳过异常缓存值，防止单个脏数据中断整批刷新
            if (!(value instanceof JSONObject)) {
                return;
            }
            Long userId = ((JSONObject) value).getLong("userId");
            LoginUser target = userMap.get(userId);
            if (target == null) {
                return;
            }
            String token = key.replace(CacheConstants.LOGIN_TOKEN_KEY, "");
            matchedTokens.put(token, target);
        });
        // 逐个已登录 token 写回最新权限与数据范围
        for (Map.Entry<String, LoginUser> entry : matchedTokens.entrySet()) {
            LoginUser loginUser = entry.getValue();
            loginUser.setToken(entry.getKey());
            refreshToken(loginUser);
        }
    }


    /**
     * 设置用户代理信息
     *
     * @param loginUser 登录信息
     */
    public void setUserAgent(LoginUser loginUser) {
        UserAgent userAgent = UserAgent.parseUserAgentString(ServletUtils.getRequest().getHeader("User-Agent"));
        String ip = IpUtils.getIpAddr(ServletUtils.getRequest());
        loginUser.setIpaddr(ip);
        loginUser.setLoginLocation(AddressUtils.getRealAddressByIP(ip));
        loginUser.setBrowser(userAgent.getBrowser().getName());
        loginUser.setOs(userAgent.getOperatingSystem().getName());
    }

    /**
     * 从数据声明生成令牌
     *
     * @param claims 数据声明
     * @return 令牌
     */
    private String createToken(Map<String, Object> claims) {
        String token = Jwts.builder()
                .setClaims(claims)
                .signWith(generateKey(secret), SignatureAlgorithm.HS512)
                .compact();
        return token;
    }

    /**
     * 从数据声明生成长效令牌
     *
     * @param claims 数据声明
     * @return 令牌
     */
    private String createLongTimeToken(Map<String, Object> claims) {
        Date expirationDate = new Date(System.currentTimeMillis() + (24*3600*1000));
        String token = Jwts.builder()
                .setClaims(claims)
                .setExpiration(expirationDate)
                .signWith(generateKey(secret), SignatureAlgorithm.HS512)
                .compact();
        return token;
    }

    /**
     * 从令牌中获取数据声明
     *
     * @param token 令牌
     * @return 数据声明
     */
    private Claims parseToken(String token) {
        return Jwts.parserBuilder()
                .setSigningKey(Base64.decodeBase64(secret))
                .build()
                .parseClaimsJws(token)
                .getBody();
    }

    /**
     * 从令牌中获取用户名
     *
     * @param token 令牌
     * @return 用户名
     */
    public String getUsernameFromToken(String token) {
        Claims claims = parseToken(token);
        return claims.getSubject();
    }

    /**
     * 获取请求token
     *
     * @param request
     * @return token
     */
    private String getToken(HttpServletRequest request) {
        String token = request.getHeader(header);
        if (StringUtils.isNotEmpty(token) && token.startsWith(Constants.TOKEN_PREFIX)) {
            token = token.replace(Constants.TOKEN_PREFIX, "");
        }
        return token;
    }

    private String getTokenKey(String token) {
        return ACCESS_TOKEN + token;
    }
}
