-- 分布式令牌桶
-- KEYS[1] 桶 key
-- ARGV[1] 桶容量（允许的瞬时突发量）
-- ARGV[2] 每秒补充的令牌数（稳态放行速率）
-- ARGV[3] 本次需要取走的令牌数（网关固定为 1）
-- 返回 {allowed, remainingTokens, retryAfterMillis}

local key = KEYS[1]
local capacity = tonumber(ARGV[1])
local rate = tonumber(ARGV[2])
local permits = tonumber(ARGV[3])

-- 时间统一取 Redis 服务器时间，而不是各网关实例的本机时间：
-- 多实例部署时机器时钟必然有毫秒级漂移，用本机时间会让「补令牌」这件事
-- 被走得最快的那个实例主导，实际速率高于配置值。这里把 Redis 当时钟源，
-- 所有实例看到的是同一个 now，补充量也就严格一致。
local t = redis.call('TIME')
local now = tonumber(t[1]) * 1000 + math.floor(tonumber(t[2]) / 1000)

local state = redis.call('HMGET', key, 'tokens', 'ts')
local tokens = tonumber(state[1])
local ts = tonumber(state[2])

-- 桶不存在（首次请求，或闲置到 key 过期）：以满桶状态开始，等于允许一次突发
if tokens == nil or ts == nil then
    tokens = capacity
    ts = now
end

-- 按流逝时间线性补充，最多补到满桶
local elapsed = now - ts
if elapsed < 0 then
    elapsed = 0
end
tokens = math.min(capacity, tokens + elapsed * rate / 1000)

local allowed = 0
local retryAfter = 0
if tokens >= permits then
    tokens = tokens - permits
    allowed = 1
else
    -- 还差多少毫秒才能攒够这次请求要的令牌
    retryAfter = math.ceil((permits - tokens) * 1000 / rate)
end

-- 状态回写与 TTL 必须在同一个脚本里完成，否则会出现「扣了令牌但没设过期」的脏 key
redis.call('HSET', key, 'tokens', tokens, 'ts', now)
local ttl = math.ceil(capacity / rate * 1000) + 1000
redis.call('PEXPIRE', key, ttl)

return {allowed, math.floor(tokens), retryAfter}
