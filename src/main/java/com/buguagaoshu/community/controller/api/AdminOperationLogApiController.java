package com.buguagaoshu.community.controller.api;

import com.buguagaoshu.community.annotation.RequirePermission;
import com.buguagaoshu.community.constant.PermissionCodes;
import com.buguagaoshu.community.dto.PaginationDto;
import com.buguagaoshu.community.dto.ResultDTO;
import com.buguagaoshu.community.mapper.AdminOperationLogMapper;
import com.buguagaoshu.community.model.AdminOperationLog;
import com.buguagaoshu.community.util.NumberUtils;
import com.mybatisflex.core.query.QueryWrapper;
import org.apache.commons.lang3.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static com.buguagaoshu.community.model.table.AdminOperationLogTableDef.ADMIN_OPERATION_LOG;

/**
 * 管理操作审计查询（只读）。
 *
 * <p>任何后台账号都可以查看审计流水：审计的价值在于互相监督，
 * 不设置额外的查看权限门槛，但也不提供任何修改/删除入口。
 */
@RestController
@RequestMapping("/api/admin/operations")
@RequirePermission(PermissionCodes.ADMIN_ACCESS)
public class AdminOperationLogApiController {

    private final AdminOperationLogMapper logMapper;

    public AdminOperationLogApiController(AdminOperationLogMapper logMapper) {
        this.logMapper = logMapper;
    }

    @GetMapping
    public ResultDTO<PaginationDto<AdminOperationLog>> list(
            @RequestParam(value = "page", defaultValue = "1") String page,
            @RequestParam(value = "size", defaultValue = "20") String size,
            @RequestParam(value = "operation", required = false) String operation,
            @RequestParam(value = "keyword", required = false) String keyword) {
        String operationFilter = StringUtils.trimToNull(operation);
        String search = StringUtils.trimToNull(keyword);

        long total = logMapper.selectCountByQuery(condition(operationFilter, search));
        long[] param = NumberUtils.getPageAndSize(page, size, total);
        List<AdminOperationLog> rows = logMapper.selectListByQuery(
                condition(operationFilter, search)
                        .orderBy(ADMIN_OPERATION_LOG.ID.desc())
                        .limit(param[0], param[1]));

        PaginationDto<AdminOperationLog> result = new PaginationDto<>();
        result.setData(rows);
        result.setAllCount(total);
        result.setPagination(param[2], param[3], param[1]);
        return ResultDTO.okOf(result);
    }

    private QueryWrapper condition(String operation, String keyword) {
        QueryWrapper query = QueryWrapper.create();
        if (operation != null) {
            query.and(ADMIN_OPERATION_LOG.OPERATION.eq(operation));
        }
        if (keyword != null) {
            query.and(ADMIN_OPERATION_LOG.OPERATOR_NAME.like(keyword));
        }
        return query;
    }
}
