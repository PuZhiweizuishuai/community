package com.buguagaoshu.community.service;

import com.buguagaoshu.community.dto.PaginationDto;
import com.buguagaoshu.community.model.SensitiveWord;

import java.util.List;

/**
 * 内容安全词库：后台维护词条，内容发布前做 DFA 匹配。
 */
public interface SensitiveWordService {

    /**
     * 文本是否命中敏感词（忽略大小写）
     */
    boolean contains(String text);

    /**
     * 返回命中的第一个敏感词，未命中返回 null（仅用于日志与审核说明）
     */
    String firstHit(String text);

    /**
     * 返回文本命中的全部敏感词（按出现顺序去重），未命中返回空列表。
     * 供后台审核列表/详情标注「机审命中」用，调用方自行限制展示条数。
     */
    List<String> findAll(String text);

    /**
     * 后台分页查询词条
     */
    PaginationDto<SensitiveWord> list(String page, String size, String keyword);

    /**
     * 新增词条（重复词条直接忽略）
     */
    void add(String word, long operatorId);

    /**
     * 删除词条
     */
    void delete(long id);

    /**
     * 词库总量
     */
    long count();
}
