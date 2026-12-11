package com.buguagaoshu.community.component;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * 敏感词复检结果缓存（只服务长文）。
 *
 * <p>审核列表每次翻页 / 审核动作后 reload 都会重新扫一遍本页正文；DFA 扫描本身很便宜
 * （5 万字符约 0.5ms），但审核动作后的刷新会让同一页 20 条里的 19 条被重复扫描。
 * 这里按「内容版本号」缓存命中词，翻页与刷新时直接命中。
 *
 * <p>三个约束：
 * <ol>
 *   <li><b>本地内存，不走 Redis</b>：一次 Redis 往返 0.3~1ms，正好抵消要省的扫描时间；</li>
 *   <li><b>key 用版本号而非内容哈希</b>：questions.alterTime / comments.modifiedTime 编辑即变，
 *       改过自然落到新 key，不需要任何主动失效；对 5 万字正文算哈希本身要 0.1ms，也不划算；</li>
 *   <li><b>TTL 不超过词库重载周期</b>：词库自己最长 60 秒才刷新一次，缓存再久就会让标注
 *       比词库本身还旧，默认 30 秒。</li>
 * </ol>
 */
@Component
@Slf4j
public class SensitiveScanCache {

    private record Entry(List<String> words, long expireAt) {
    }

    /** 缓存有效期：<=0 表示关闭缓存（线上可随时降级） */
    private final long ttlMillis;

    /** 低于该长度的内容直接扫描：查一次缓存比扫一遍还贵 */
    private final int minLength;

    private final int maxEntries;

    private final LongSupplier clock;

    private final ConcurrentHashMap<String, Entry> cache = new ConcurrentHashMap<>();

    // 存在两个构造器，Spring 7 不再自动挑选，必须显式声明容器用哪一个
    @org.springframework.beans.factory.annotation.Autowired
    public SensitiveScanCache(
            @Value("${app.review.sensitive-cache.ttl-seconds:30}") long ttlSeconds,
            @Value("${app.review.sensitive-cache.min-length:8000}") int minLength,
            @Value("${app.review.sensitive-cache.max-entries:2048}") int maxEntries) {
        this(ttlSeconds * 1000L, minLength, maxEntries, System::currentTimeMillis);
    }

    /** 显式指定 TTL / 阈值 / 时钟：单测注入可控时钟，或非 Spring 场景自行装配 */
    public SensitiveScanCache(long ttlMillis, int minLength, int maxEntries, LongSupplier clock) {
        this.ttlMillis = ttlMillis;
        this.minLength = Math.max(0, minLength);
        this.maxEntries = Math.max(16, maxEntries);
        this.clock = clock;
    }

    /** 该长度的内容是否值得进缓存 */
    public boolean cacheable(int totalLength) {
        return ttlMillis > 0 && totalLength >= minLength;
    }

    /**
     * 读取缓存。
     *
     * @return null 表示没缓存过（需要重新扫描）；空列表是有效结果，表示「扫过且未命中」
     */
    public List<String> get(String key) {
        if (key == null || ttlMillis <= 0) {
            return null;
        }
        Entry entry = cache.get(key);
        if (entry == null) {
            return null;
        }
        if (entry.expireAt() <= clock.getAsLong()) {
            cache.remove(key, entry);
            return null;
        }
        return entry.words();
    }

    public void put(String key, List<String> words) {
        if (key == null || words == null || ttlMillis <= 0) {
            return;
        }
        if (cache.size() >= maxEntries) {
            sweep();
        }
        // 拷贝一份不可变列表：调用方后续不会再改它，也避免把可变 List 共享出去
        cache.put(key, new Entry(List.copyOf(words), clock.getAsLong() + ttlMillis));
    }

    /** 测试与监控用 */
    int size() {
        return cache.size();
    }

    /** 先清过期项；仍然超限就整体丢弃——冷数据重建只要 0.5ms，不值得做 LRU */
    private void sweep() {
        long now = clock.getAsLong();
        cache.entrySet().removeIf(entry -> entry.getValue().expireAt() <= now);
        if (cache.size() >= maxEntries) {
            log.debug("敏感词复检缓存达到上限 {}，整体清空", maxEntries);
            cache.clear();
        }
    }

    /** 问题版本 key：编辑正文会更新 alterTime，自动换 key */
    public static String questionKey(long questionId, long alterTime) {
        return "q:" + questionId + ':' + alterTime;
    }

    /** 评论版本 key：被驳回后重新提交会更新 modifiedTime */
    public static String commentKey(long commentId, long modifiedTime) {
        return "c:" + commentId + ':' + modifiedTime;
    }
}
