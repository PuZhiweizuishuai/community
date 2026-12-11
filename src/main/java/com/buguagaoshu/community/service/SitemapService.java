package com.buguagaoshu.community.service;

/**
 * 站点地图：为搜索引擎生成 sitemap.xml。
 */
public interface SitemapService {

    /**
     * 返回 sitemap.xml 内容（内存缓存，过期自动重建）
     */
    String xml();

    /**
     * 强制重建（定时任务调用）
     *
     * @return 最新生成的 sitemap 内容
     */
    String refresh();
}
