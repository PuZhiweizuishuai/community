package com.buguagaoshu.community.mapper;

import com.buguagaoshu.community.model.AdminOperationLog;
import com.mybatisflex.core.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 管理员操作审计日志。
 */
@Mapper
public interface AdminOperationLogMapper extends BaseMapper<AdminOperationLog> {
}
