package com.buguagaoshu.community.model;

import com.mybatisflex.annotation.Id;
import com.mybatisflex.annotation.KeyType;
import com.mybatisflex.annotation.Table;
import lombok.Data;

/**
 * 用户拉黑关系：userId 拉黑了 blockUserId。
 *
 * <p>拉黑是双向屏蔽：发起人看不到对方的内容与评论，对方也看不到发起人的。
 */
@Data
@Table(value = "user_blocks", camelToUnderline = false)
public class UserBlock {
    @Id(keyType = KeyType.Auto)
    private long id;

    /**
     * 拉黑发起人
     */
    private long userId;

    /**
     * 被拉黑用户
     */
    private long blockUserId;

    private long createTime;
}
