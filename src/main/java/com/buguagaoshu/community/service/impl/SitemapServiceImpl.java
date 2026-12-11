package com.buguagaoshu.community.service.impl;

import com.buguagaoshu.community.enums.ReviewStatusEnum;
import com.buguagaoshu.community.mapper.QuestionMapper;
import com.buguagaoshu.community.mapper.TagClassMapper;
import com.buguagaoshu.community.model.Question;
import com.buguagaoshu.community.model.TagClass;
import com.buguagaoshu.community.service.SitemapService;
import com.mybatisflex.core.query.QueryWrapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

import static com.buguagaoshu.community.model.table.QuestionTableDef.QUESTION;
import static com.buguagaoshu.community.model.table.TagClassTableDef.TAG_CLASS;

/**
 * sitemap 生成（对应改进建议 10.2）。
 *
 * <p>内容型站点需要给爬虫一份稳定的入口清单：首页、话题广场、公开话题页与公开帖子。
 * 只收录已审核通过、所属话题公开可见的内容，避免把审核区与私有话题暴露给搜索引擎。
 */
@Service
@Slf4j
public class SitemapServiceImpl implements SitemapService {

    /** 单次最多收录的帖子数：sitemap 单文件上限 5 万条，这里保守取 5000 */
    private static final int MAX_QUESTIONS = 5000;

    /** 最多收录的话题数 */
    private static final int MAX_TOPICS = 1000;

    /** 内存缓存时长：帖子更新频率不高，30 分钟足够 */
    private static final long CACHE_MILLIS = 30 * 60 * 1000L;

    private static final DateTimeFormatter DATE = DateTimeFormatter.ISO_LOCAL_DATE
            .withZone(ZoneId.systemDefault());

    private final QuestionMapper questionMapper;

    private final TagClassMapper tagClassMapper;

    /** 站点对外访问地址：与找回密码链接共用同一份配置 */
    private final String siteUrl;

    private volatile String cachedXml = "";

    private volatile long cachedAt = 0L;

    public SitemapServiceImpl(QuestionMapper questionMapper, TagClassMapper tagClassMapper,
                              @Value("${app.frontend-base-url:http://localhost:8080}") String siteUrl) {
        this.questionMapper = questionMapper;
        this.tagClassMapper = tagClassMapper;
        this.siteUrl = siteUrl.endsWith("/") ? siteUrl.substring(0, siteUrl.length() - 1) : siteUrl;
    }

    @Override
    public String xml() {
        long now = System.currentTimeMillis();
        if (now - cachedAt < CACHE_MILLIS && !cachedXml.isEmpty()) {
            return cachedXml;
        }
        return refresh();
    }

    @Override
    public synchronized String refresh() {
        try {
            cachedXml = build();
        } catch (Exception e) {
            log.warn("sitemap 生成失败，继续使用上一份缓存：{}", e.getMessage());
            if (cachedXml.isEmpty()) {
                cachedXml = build(emptyLocations());
            }
        }
        cachedAt = System.currentTimeMillis();
        return cachedXml;
    }

    private String build() {
        StringBuilder xml = new StringBuilder(4096);
        xml.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        xml.append("<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">\n");
        appendUrl(xml, siteUrl + "/", null);
        appendUrl(xml, siteUrl + "/topics", null);

        List<TagClass> topics = tagClassMapper.selectListByQuery(QueryWrapper.create()
                .where(TAG_CLASS.REVIEW_STATUS.eq(ReviewStatusEnum.APPROVED.getStatus()))
                .and(TAG_CLASS.STATUS.eq(1))
                .and(TAG_CLASS.VISIBILITY.eq(0))
                .orderBy(TAG_CLASS.ID.desc())
                .limit(0, MAX_TOPICS));
        for (TagClass topic : topics) {
            appendUrl(xml, siteUrl + "/topics/" + topic.getId(), null);
        }

        List<Question> questions = questionMapper.selectListByQuery(QueryWrapper.create()
                .where(QUESTION.STATUS.eq(1))
                .and(QUESTION.REVIEW_STATUS.eq(ReviewStatusEnum.APPROVED.getStatus()))
                .and(QuestionMapper.PUBLIC_TOPIC_CONDITION)
                .orderBy(QUESTION.ALTER_TIME.desc())
                .limit(0, MAX_QUESTIONS)
                .select(QUESTION.QUESTION_ID, QUESTION.ALTER_TIME));
        for (Question question : questions) {
            appendUrl(xml, siteUrl + "/question/" + question.getQuestionId(),
                    question.getAlterTime() > 0 ? formatDate(question.getAlterTime()) : null);
        }

        xml.append("</urlset>");
        return xml.toString();
    }

    private String build(List<String> locations) {
        StringBuilder xml = new StringBuilder(256);
        xml.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        xml.append("<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">\n");
        for (String location : locations) {
            appendUrl(xml, location, null);
        }
        xml.append("</urlset>");
        return xml.toString();
    }

    private List<String> emptyLocations() {
        return List.of(siteUrl + "/", siteUrl + "/topics");
    }

    private void appendUrl(StringBuilder xml, String location, String lastmod) {
        xml.append("  <url><loc>").append(location).append("</loc>");
        if (lastmod != null) {
            xml.append("<lastmod>").append(lastmod).append("</lastmod>");
        }
        xml.append("</url>\n");
    }

    private String formatDate(long epochMillis) {
        return DATE.format(Instant.ofEpochMilli(epochMillis));
    }
}
