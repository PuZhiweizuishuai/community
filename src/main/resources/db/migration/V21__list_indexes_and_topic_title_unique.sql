-- ===========================================================================
-- V21: 列表查询复合索引补齐 + 话题标题唯一约束
--
-- 1) 公开列表（首页 / 话题页 / 搜索）的 WHERE 恒含 status + reviewStatus，
--    排序按 alterTime / 主键，现有索引缺少 reviewStatus 列，只能回表过滤；
-- 2) 评论一级列表（questionId + type + status + reviewStatus）按 createTime 排序，
--    现有 idx_comment_question_type_status 缺 reviewStatus 与排序列；
-- 3) topics.title 在应用层判重（后台保存、用户申请话题），并发下仍可能写入重复标题，
--    补唯一键由数据库兜底。
--
-- 全部 DDL 通过 information_schema 判断后动态执行，兼容 DDL 已执行但 Flyway 未记录
-- 的中断场景（MySQL 的 ALTER TABLE 会隐式提交，不能依赖事务回滚）。
-- ===========================================================================

-- ---------------------------------------------------------------------------
-- 1. questions：补 reviewStatus 复合索引
-- ---------------------------------------------------------------------------
SET @ddl = IF(
        EXISTS(SELECT 1
               FROM information_schema.statistics
               WHERE table_schema = DATABASE()
                 AND table_name = 'questions'
                 AND index_name = 'idx_questions_status_review_alter'),
        'SELECT 1',
        'CREATE INDEX `idx_questions_status_review_alter` ON `questions` (`status`, `reviewStatus`, `alterTime`)'
    );
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl = IF(
        EXISTS(SELECT 1
               FROM information_schema.statistics
               WHERE table_schema = DATABASE()
                 AND table_name = 'questions'
                 AND index_name = 'idx_questions_class_status_review'),
        'SELECT 1',
        'CREATE INDEX `idx_questions_class_status_review` ON `questions` (`classification`, `status`, `reviewStatus`)'
    );
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- ---------------------------------------------------------------------------
-- 2. comments：一级评论列表索引（过滤 + 排序一次覆盖）
-- ---------------------------------------------------------------------------
SET @ddl = IF(
        EXISTS(SELECT 1
               FROM information_schema.statistics
               WHERE table_schema = DATABASE()
                 AND table_name = 'comments'
                 AND index_name = 'idx_comment_question_type_status_review_time'),
        'SELECT 1',
        'CREATE INDEX `idx_comment_question_type_status_review_time` ON `comments` (`questionId`, `type`, `status`, `reviewStatus`, `createTime`)'
    );
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- ---------------------------------------------------------------------------
-- 3. 删除被新复合索引完全覆盖的旧索引
--    idx_questions_status_review_alter 的最左前缀 status 与排序列 alterTime
--    idx_questions_class_status_review 的最左前缀 classification + status
--    其余索引（userId / tag / createTime）与查询模式不同，保留待 performance_schema 验证。
-- ---------------------------------------------------------------------------
SET @ddl = IF(
        EXISTS(SELECT 1
               FROM information_schema.statistics
               WHERE table_schema = DATABASE()
                 AND table_name = 'questions'
                 AND index_name = 'idx_questions_status_alter'),
        'DROP INDEX `idx_questions_status_alter` ON `questions`',
        'SELECT 1'
    );
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @ddl = IF(
        EXISTS(SELECT 1
               FROM information_schema.statistics
               WHERE table_schema = DATABASE()
                 AND table_name = 'questions'
                 AND index_name = 'idx_questions_class_status'),
        'DROP INDEX `idx_questions_class_status` ON `questions`',
        'SELECT 1'
    );
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- ---------------------------------------------------------------------------
-- 4. topics.title 唯一键：仅当历史数据无重复标题时创建，避免迁移直接失败。
--    若这里被跳过，请先手工合并重复话题（重命名或删除）后重建索引：
--    ALTER TABLE `topics` ADD UNIQUE KEY `uk_topics_title` (`title`);
-- ---------------------------------------------------------------------------
SET @duplicateTitles = (SELECT COUNT(*)
                        FROM (SELECT `title` FROM `topics` GROUP BY `title` HAVING COUNT(*) > 1) duplicated);
SET @ddl = IF(
        @duplicateTitles = 0 AND NOT EXISTS(SELECT 1
                                           FROM information_schema.statistics
                                           WHERE table_schema = DATABASE()
                                             AND table_name = 'topics'
                                             AND index_name = 'uk_topics_title'),
        'ALTER TABLE `topics` ADD UNIQUE KEY `uk_topics_title` (`title`)',
        'SELECT 1'
    );
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 验证：
--   SHOW INDEX FROM questions;  应存在 idx_questions_status_review_alter / idx_questions_class_status_review
--   SHOW INDEX FROM comments;   应存在 idx_comment_question_type_status_review_time
--   SHOW INDEX FROM topics;     应存在 uk_topics_title（无重复标题时）
