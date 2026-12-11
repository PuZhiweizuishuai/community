package com.buguagaoshu.community.schedule;

import com.buguagaoshu.community.component.RedisSchedulerLock;
import com.buguagaoshu.community.service.SitemapService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * 定时重建 sitemap：内容型站点的收录入口需要保持较新，
 * 但也没必要每次请求都全表扫描，这里每 6 小时刷新一次内存缓存。
 */
@Component
@Slf4j
public class SitemapTasks {

    private final SitemapService sitemapService;

    private final RedisSchedulerLock schedulerLock;

    public SitemapTasks(SitemapService sitemapService, RedisSchedulerLock schedulerLock) {
        this.sitemapService = sitemapService;
        this.schedulerLock = schedulerLock;
    }

    @Scheduled(initialDelay = 120_000, fixedRate = 21_600_000)
    public void refreshSitemap() {
        if (!schedulerLock.tryLock("sitemap", Duration.ofMinutes(5))) {
            return;
        }
        try {
            sitemapService.refresh();
            log.info("sitemap 刷新完成");
        } catch (Exception e) {
            log.error("sitemap 刷新失败：{}", e.getMessage());
        } finally {
            schedulerLock.unlock("sitemap");
        }
    }
}
