package com.buguagaoshu.community.service.impl;

import com.buguagaoshu.community.dto.PaginationDto;
import com.buguagaoshu.community.exception.CustomizeErrorCode;
import com.buguagaoshu.community.exception.CustomizeException;
import com.buguagaoshu.community.mapper.SensitiveWordMapper;
import com.buguagaoshu.community.model.SensitiveWord;
import com.buguagaoshu.community.service.SensitiveWordService;
import com.buguagaoshu.community.util.NumberUtils;
import com.mybatisflex.core.query.QueryWrapper;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static com.buguagaoshu.community.model.table.SensitiveWordTableDef.SENSITIVE_WORD;

/**
 * 敏感词匹配：词库整表加载后在内存构建 DFA（字典树），匹配复杂度只与文本长度有关。
 *
 * <p>词库变更后本实例立即重建；多实例部署时其余节点最长在
 * {@link #RELOAD_INTERVAL_MILLIS} 后生效，词库属于低频变更数据，可接受该延迟。
 */
@Service
@Slf4j
public class SensitiveWordServiceImpl implements SensitiveWordService {

    /** 词库自动重载间隔：兜底其它实例的变更 */
    private static final long RELOAD_INTERVAL_MILLIS = 60_000L;

    /** 单个词条长度上限，与 sensitive_words.word varchar(100) 保持一致 */
    private static final int MAX_WORD_LENGTH = 100;

    private final SensitiveWordMapper sensitiveWordMapper;

    private volatile TrieNode root = new TrieNode();

    private volatile long loadedAt = 0L;

    public SensitiveWordServiceImpl(SensitiveWordMapper sensitiveWordMapper) {
        this.sensitiveWordMapper = sensitiveWordMapper;
    }

    @Override
    public boolean contains(String text) {
        return firstHit(text) != null;
    }

    @Override
    public String firstHit(String text) {
        if (StringUtils.isBlank(text)) {
            return null;
        }
        ensureLoaded();
        String lower = text.toLowerCase(Locale.ROOT);
        for (int i = 0; i < lower.length(); i++) {
            TrieNode node = root;
            for (int j = i; j < lower.length(); j++) {
                node = node.children.get(lower.charAt(j));
                if (node == null) {
                    break;
                }
                if (node.terminal != null) {
                    return node.terminal;
                }
            }
        }
        return null;
    }

    @Override
    public List<String> findAll(String text) {
        if (StringUtils.isBlank(text)) {
            return List.of();
        }
        ensureLoaded();
        String lower = text.toLowerCase(Locale.ROOT);
        // 同一词条在长文中可能多次出现，这里按首次出现顺序去重
        Set<String> hits = new LinkedHashSet<>();
        for (int i = 0; i < lower.length(); i++) {
            TrieNode node = root;
            for (int j = i; j < lower.length(); j++) {
                node = node.children.get(lower.charAt(j));
                if (node == null) {
                    break;
                }
                if (node.terminal != null) {
                    hits.add(node.terminal);
                }
            }
        }
        return new ArrayList<>(hits);
    }

    @Override
    public PaginationDto<SensitiveWord> list(String page, String size, String keyword) {
        String search = StringUtils.trimToNull(keyword);
        QueryWrapper condition = QueryWrapper.create();
        if (search != null) {
            condition.and(SENSITIVE_WORD.WORD.like(search));
        }
        long total = sensitiveWordMapper.selectCountByQuery(condition);
        long[] param = NumberUtils.getPageAndSize(page, size, total);

        QueryWrapper query = QueryWrapper.create();
        if (search != null) {
            query.and(SENSITIVE_WORD.WORD.like(search));
        }
        query.orderBy(SENSITIVE_WORD.ID.desc()).limit(param[0], param[1]);
        List<SensitiveWord> words = sensitiveWordMapper.selectListByQuery(query);

        PaginationDto<SensitiveWord> result = new PaginationDto<>();
        result.setData(words);
        result.setAllCount(total);
        result.setPagination(param[2], param[3], param[1]);
        return result;
    }

    @Override
    public void add(String word, long operatorId) {
        String clean = normalize(word);
        if (clean == null) {
            throw new CustomizeException(CustomizeErrorCode.PARAM_ERROR.getCode(),
                    "敏感词不能为空，且不能超过 " + MAX_WORD_LENGTH + " 个字符");
        }
        if (sensitiveWordMapper.selectCountByQuery(QueryWrapper.create()
                .where(SENSITIVE_WORD.WORD.eq(clean))) > 0) {
            throw new CustomizeException(CustomizeErrorCode.CONFLICT.getCode(), "该敏感词已存在");
        }
        SensitiveWord entity = new SensitiveWord();
        entity.setWord(clean);
        entity.setCreateBy(operatorId);
        entity.setCreateTime(System.currentTimeMillis());
        sensitiveWordMapper.insertSelective(entity);
        reload();
    }

    @Override
    public void delete(long id) {
        sensitiveWordMapper.deleteById(id);
        reload();
    }

    @Override
    public long count() {
        return sensitiveWordMapper.selectCountByQuery(QueryWrapper.create());
    }

    private String normalize(String word) {
        String clean = StringUtils.trimToNull(word);
        if (clean == null || clean.length() > MAX_WORD_LENGTH) {
            return null;
        }
        return clean.toLowerCase(Locale.ROOT);
    }

    /** 词库过期才重新加载，避免每次发帖都查一次词库 */
    private void ensureLoaded() {
        if (System.currentTimeMillis() - loadedAt < RELOAD_INTERVAL_MILLIS) {
            return;
        }
        synchronized (this) {
            if (System.currentTimeMillis() - loadedAt < RELOAD_INTERVAL_MILLIS) {
                return;
            }
            reload();
        }
    }

    /** 重建 DFA；词库不可用时保留上一份快照，只记录日志 */
    private synchronized void reload() {
        try {
            TrieNode newRoot = new TrieNode();
            for (SensitiveWord item : sensitiveWordMapper.selectAllWords()) {
                String word = normalize(item.getWord());
                if (word == null) {
                    continue;
                }
                TrieNode node = newRoot;
                for (int i = 0; i < word.length(); i++) {
                    node = node.children.computeIfAbsent(word.charAt(i), key -> new TrieNode());
                }
                node.terminal = word;
            }
            root = newRoot;
            loadedAt = System.currentTimeMillis();
        } catch (Exception e) {
            loadedAt = System.currentTimeMillis();
            log.warn("敏感词库加载失败，继续使用上一份快照：{}", e.getMessage());
        }
    }

    private static final class TrieNode {
        private final Map<Character, TrieNode> children = new HashMap<>();

        /** 非空表示从根到该节点构成一个完整词条 */
        private String terminal;
    }
}
