package com.buguagaoshu.community.mapper;

import com.buguagaoshu.community.model.FollowTopic;
import com.mybatisflex.core.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * create          2019-10-27 12:09
 */
@Mapper
public interface FollowTopicMapper extends BaseMapper<FollowTopic> {

    /**
     * 我的关注话题：标题与图标按 topicId join topics 实时读取，
     * 不再依赖 follow_topics 里已删除的冗余快照列。
     * 话题被彻底删除后其关注关系自然不再返回。
     */
    @Select("select ft.followTopicId, ft.topicId, t.title as topicTitle, t.image as topicImage, " +
            "ft.userId, ft.createTime from follow_topics ft join topics t on t.id = ft.topicId " +
            "where ft.userId = #{userId} order by ft.followTopicId desc")
    List<FollowTopic> selectUserFollowTopic(@Param("userId") long userId);
}
