package com.buguagaoshu.community.mapper;

import com.buguagaoshu.community.model.SensitiveWord;
import com.mybatisflex.core.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 敏感词库。
 */
@Mapper
public interface SensitiveWordMapper extends BaseMapper<SensitiveWord> {

    /**
     * 加载全部词条：词库规模通常只有数百条，整表加载后在内存构建 DFA，
     * 避免每次内容校验都查库。
     */
    @Select("select id, word, createBy, createTime from sensitive_words order by id asc")
    List<SensitiveWord> selectAllWords();
}
