-- ===========================================================================
-- V23: 反滥用 / 审计 / 互动体验补全（对应改进建议 10.1 / 10.3 / 10.5）
--
-- 1) sensitive_words：敏感词库，命中后内容转入人工审核（机审转人审）
-- 2) admin_operation_log：高风险管理操作审计，回答「谁在什么时候改了什么」
-- 3) user_blocks：用户拉黑关系，互相不可见评论与内容
-- 4) comments.edited：评论限时编辑后的「已编辑」标记
--
-- 全部 DDL 通过 information_schema 判断后动态执行，兼容中断重跑
-- （MySQL 的 ALTER TABLE 会隐式提交，不能依赖事务回滚）。
-- ===========================================================================

-- ---------------------------------------------------------------------------
-- 1. 敏感词库
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `sensitive_words`
(
    `id`         BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `word`       VARCHAR(100) NOT NULL COMMENT '敏感词（小写存储，匹配时忽略大小写）',
    `createBy`   BIGINT       NOT NULL DEFAULT 0 COMMENT '创建人 ID',
    `createTime` BIGINT       NOT NULL DEFAULT 0 COMMENT '创建时间（毫秒时间戳）',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sensitive_word` (`word`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='内容安全敏感词库';

-- ---------------------------------------------------------------------------
-- 2. 管理操作审计日志
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `admin_operation_log`
(
    `id`           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `operatorId`   BIGINT       NOT NULL DEFAULT 0 COMMENT '操作人 ID',
    `operatorName` VARCHAR(50)  NOT NULL DEFAULT '' COMMENT '操作人昵称（冗余快照，用户改名后仍可追溯）',
    `operation`    VARCHAR(50)  NOT NULL DEFAULT '' COMMENT '操作类型编码',
    `target`       VARCHAR(50)  NOT NULL DEFAULT '' COMMENT '操作对象类型',
    `targetId`     BIGINT       NOT NULL DEFAULT 0 COMMENT '操作对象 ID',
    `detail`       VARCHAR(1000) NOT NULL DEFAULT '' COMMENT '操作详情（前后快照摘要）',
    `ip`           VARCHAR(64)  NOT NULL DEFAULT '' COMMENT '操作来源 IP',
    `success`      TINYINT      NOT NULL DEFAULT 1 COMMENT '是否成功：1 成功，0 失败',
    `errorMsg`     VARCHAR(255) NOT NULL DEFAULT '' COMMENT '失败原因',
    `createTime`   BIGINT       NOT NULL DEFAULT 0 COMMENT '操作时间（毫秒时间戳）',
    PRIMARY KEY (`id`),
    KEY `idx_admin_op_time` (`createTime`),
    KEY `idx_admin_op_operator` (`operatorId`, `createTime`),
    KEY `idx_admin_op_type` (`operation`, `createTime`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='管理员操作审计日志';

-- ---------------------------------------------------------------------------
-- 3. 用户拉黑
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `user_blocks`
(
    `id`          BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
    `userId`      BIGINT NOT NULL COMMENT '拉黑发起人 ID',
    `blockUserId` BIGINT NOT NULL COMMENT '被拉黑用户 ID',
    `createTime`  BIGINT NOT NULL DEFAULT 0 COMMENT '拉黑时间（毫秒时间戳）',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_user_block` (`userId`, `blockUserId`),
    KEY `idx_user_block_target` (`blockUserId`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='用户拉黑关系';

-- ---------------------------------------------------------------------------
-- 4. 评论编辑标记
-- ---------------------------------------------------------------------------
SET @ddl = IF(
        EXISTS(SELECT 1
               FROM information_schema.columns
               WHERE table_schema = DATABASE()
                 AND table_name = 'comments'
                 AND column_name = 'edited'),
        'SELECT 1',
        'ALTER TABLE `comments` ADD COLUMN `edited` TINYINT NOT NULL DEFAULT 0 COMMENT ''是否被作者编辑过：1 是'' AFTER `modifiedTime`'
    );
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 验证：
--   SHOW TABLES LIKE 'sensitive_words'; / 'admin_operation_log'; / 'user_blocks';
--   SHOW COLUMNS FROM comments LIKE 'edited';
