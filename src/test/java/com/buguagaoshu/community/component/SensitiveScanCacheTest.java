package com.buguagaoshu.community.component;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 敏感词复检缓存的三类场景：命中、过期、内容版本变化。
 *
 * <p>时钟可控，避免依赖 sleep 造成的不稳定。
 */
class SensitiveScanCacheTest {

    /** 可推进的测试时钟 */
    private static final class FakeClock {
        private final AtomicLong now = new AtomicLong(1_000_000L);

        long get() {
            return now.get();
        }

        void advance(long millis) {
            now.addAndGet(millis);
        }
    }

    private static final int MIN_LENGTH = 100;

    @Test
    void cachedWordsAreReturnedOnSecondRead() {
        FakeClock clock = new FakeClock();
        SensitiveScanCache cache = new SensitiveScanCache(30_000L, MIN_LENGTH, 64, clock::get);
        String key = SensitiveScanCache.questionKey(69, 1_700_000_000_000L);

        assertTrue(cache.cacheable(5_000));
        // 第一次：未命中
        assertNull(cache.get(key));

        cache.put(key, List.of("测试", "锤子"));
        assertEquals(List.of("测试", "锤子"), cache.get(key));

        // 空列表代表「扫过且未命中」，是有效结果而不是未命中，否则等于每次都要重扫
        String cleanKey = SensitiveScanCache.questionKey(70, 1L);
        cache.put(cleanKey, List.of());
        assertEquals(List.of(), cache.get(cleanKey));
        assertEquals(2, cache.size());
    }

    @Test
    void entryExpiresAfterTtl() {
        FakeClock clock = new FakeClock();
        SensitiveScanCache cache = new SensitiveScanCache(30_000L, MIN_LENGTH, 64, clock::get);
        String key = SensitiveScanCache.questionKey(69, 1L);
        cache.put(key, List.of("测试"));

        clock.advance(29_999L);
        assertEquals(List.of("测试"), cache.get(key));

        // 到期后读到的是 null（需要重扫），并且过期项被顺手清掉
        clock.advance(2L);
        assertNull(cache.get(key));
        assertEquals(0, cache.size());
    }

    @Test
    void editedContentUsesNewVersionKey() {
        FakeClock clock = new FakeClock();
        SensitiveScanCache cache = new SensitiveScanCache(30_000L, MIN_LENGTH, 64, clock::get);

        String oldKey = SensitiveScanCache.questionKey(69, 1_700_000_000_000L);
        cache.put(oldKey, List.of("测试"));

        // 作者编辑正文 → alterTime 变化 → 新 key 未命中，不会读到旧内容的命中词
        String newKey = SensitiveScanCache.questionKey(69, 1_700_000_900_000L);
        assertNull(cache.get(newKey));
        assertEquals(List.of("测试"), cache.get(oldKey));

        // 评论同理：重新提交会刷新 modifiedTime
        String c1 = SensitiveScanCache.commentKey(20, 100L);
        String c2 = SensitiveScanCache.commentKey(20, 200L);
        cache.put(c1, List.of("灌水"));
        assertNull(cache.get(c2));
        assertEquals(List.of("灌水"), cache.get(c1));
    }

    @Test
    void shortTextIsNotCached() {
        SensitiveScanCache cache = new SensitiveScanCache(30_000L, MIN_LENGTH, 64, () -> 0L);

        assertTrue(cache.cacheable(MIN_LENGTH));
        // 评论最长 5000 字符但阈值是「总长度」，短评论不该进缓存
        assertFalse(cache.cacheable(MIN_LENGTH - 1));
    }

    @Test
    void cacheCanBeDisabledAndNeverGrowsWhenFull() {
        // ttl <= 0 视为关闭
        SensitiveScanCache disabled = new SensitiveScanCache(0L, MIN_LENGTH, 64, () -> 0L);
        disabled.put("q:1:1", List.of("测试"));
        assertNull(disabled.get("q:1:1"));
        assertFalse(disabled.cacheable(10_000));

        // 达到上限时清理过期项；全部未过期则整体丢弃，内存不会无限增长
        FakeClock clock = new FakeClock();
        SensitiveScanCache cache = new SensitiveScanCache(1_000L, 0, 16, clock::get);
        for (int i = 0; i < 40; i++) {
            cache.put("q:" + i + ":1", List.of("词" + i));
        }
        assertTrue(cache.size() <= 16);
    }
}
