-- ===========================================================================
-- V22: 删除 follow_topics 的话题标题/图标冗余快照列
--
-- 关注列表改为按 topicId join topics 实时读取标题与图标，
-- 冗余快照在话题改名/换图标后会长期 stale，故整体下线。
--
-- 使用 information_schema 判断后动态执行，兼容 DDL 已执行但 Flyway 未记录
-- 的中断场景（MySQL 的 ALTER TABLE 会隐式提交，不能依赖事务回滚）。
-- ===========================================================================

SET @ddl = IF(
        EXISTS(SELECT 1
               FROM information_schema.columns
               WHERE table_schema = DATABASE()
                 AND table_name = 'follow_topics'
                 AND column_name = 'topicTitle'),
        'ALTER TABLE `follow_topics` DROP COLUMN `topicTitle`',
        'SELECT 1'
    );
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl = IF(
        EXISTS(SELECT 1
               FROM information_schema.columns
               WHERE table_schema = DATABASE()
                 AND table_name = 'follow_topics'
                 AND column_name = 'topicImage'),
        'ALTER TABLE `follow_topics` DROP COLUMN `topicImage`',
        'SELECT 1'
    );
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 验证：SHOW COLUMNS FROM follow_topics; 应只剩 followTopicId / topicId / userId / createTime
