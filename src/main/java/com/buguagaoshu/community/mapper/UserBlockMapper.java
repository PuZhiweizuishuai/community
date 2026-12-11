package com.buguagaoshu.community.mapper;

import com.buguagaoshu.community.model.UserBlock;
import com.mybatisflex.core.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 用户拉黑关系。
 */
@Mapper
public interface UserBlockMapper extends BaseMapper<UserBlock> {

    /**
     * 我拉黑的人
     */
    @Select("select blockUserId from user_blocks where userId = #{userId}")
    List<Long> selectBlockedIds(@Param("userId") long userId);

    /**
     * 拉黑我的人
     */
    @Select("select userId from user_blocks where blockUserId = #{userId}")
    List<Long> selectBlockerIds(@Param("userId") long userId);

    @Select("select count(*) from user_blocks where userId = #{userId} and blockUserId = #{blockUserId}")
    long countBlock(@Param("userId") long userId, @Param("blockUserId") long blockUserId);

    @Select("select count(*) from user_blocks " +
            "where (userId = #{a} and blockUserId = #{b}) or (userId = #{b} and blockUserId = #{a})")
    long countEitherWay(@Param("a") long a, @Param("b") long b);
}
