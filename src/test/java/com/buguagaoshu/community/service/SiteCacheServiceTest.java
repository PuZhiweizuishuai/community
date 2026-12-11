package com.buguagaoshu.community.service;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SiteCacheServiceTest {

    @SuppressWarnings("unchecked")
    private SiteCacheService service(Object cachedValue) {
        RedisTemplate<String, Object> redis = mock(RedisTemplate.class);
        ValueOperations<String, Object> ops = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(ops);
        when(ops.get(anyString())).thenReturn(cachedValue);
        return new SiteCacheService(redis, mock(StringRedisTemplate.class));
    }

    /**
     * 进程重启后读到旧缓存：JSON 反序列化把数字还原成 Integer，
     * 计数读取必须按 Number 归一，不能抛 ClassCastException
     */
    @Test
    void cachedIntegerCountIsReadAsLong() {
        SiteCacheService cache = service(42);
        assertEquals(42L, cache.getCount("count:list:0:0:null:0", 60_000L, () -> 7L));
    }

    /** 缓存未命中时执行回源逻辑 */
    @Test
    void missFallsBackToLoader() {
        SiteCacheService cache = service(null);
        assertEquals(7L, cache.getCount("count:list:1:0:null:0", 60_000L, () -> 7L));
    }
}
