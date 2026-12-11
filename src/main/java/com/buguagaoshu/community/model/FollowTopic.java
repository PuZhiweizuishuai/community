package com.buguagaoshu.community.model;

import com.mybatisflex.annotation.Column;
import com.mybatisflex.annotation.Id;
import com.mybatisflex.annotation.KeyType;
import com.mybatisflex.annotation.Table;
import lombok.Data;

/**
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * create          2019-10-27 12:04
 * 关注话题
 */
@Data
@Table(value = "follow_topics", camelToUnderline = false)
public class FollowTopic {
    @Id(keyType = KeyType.Auto)
    private long followTopicId;
    private long topicId;

    /**
     * 话题标题 / 图标：不再冗余落库（V22 已删除 follow_topics 的对应列），
     * 读取时按 topicId join topics 实时取，避免话题改名/换图标后关注列表展示旧快照。
     */
    @Column(ignore = true)
    private String topicTitle;

    @Column(ignore = true)
    private String topicImage;

    private long userId;
    private long createTime;
}
