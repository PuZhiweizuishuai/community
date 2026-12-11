package com.buguagaoshu.community.controller.api;

import com.buguagaoshu.community.annotation.AdminOperation;
import com.buguagaoshu.community.annotation.RequirePermission;
import com.buguagaoshu.community.constant.PermissionCodes;
import com.buguagaoshu.community.dto.PaginationDto;
import com.buguagaoshu.community.dto.ResultDTO;
import com.buguagaoshu.community.dto.SensitiveWordCreateDto;
import com.buguagaoshu.community.model.SensitiveWord;
import com.buguagaoshu.community.model.User;
import com.buguagaoshu.community.service.SensitiveWordService;
import com.buguagaoshu.community.util.AuthUtil;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 后台敏感词库维护：命中词库的内容会强制进入人工审核。
 */
@RestController
@RequestMapping("/api/admin/sensitive-words")
@RequirePermission(PermissionCodes.ADMIN_SYSTEM)
public class SensitiveWordAdminApiController {

    private final SensitiveWordService sensitiveWordService;

    public SensitiveWordAdminApiController(SensitiveWordService sensitiveWordService) {
        this.sensitiveWordService = sensitiveWordService;
    }

    @GetMapping
    public ResultDTO<PaginationDto<SensitiveWord>> list(
            @RequestParam(value = "page", defaultValue = "1") String page,
            @RequestParam(value = "size", defaultValue = "20") String size,
            @RequestParam(value = "keyword", required = false) String keyword) {
        return ResultDTO.okOf(sensitiveWordService.list(page, size, keyword));
    }

    @PostMapping
    @AdminOperation(value = "add_sensitive_word", target = "sensitive_word")
    public ResultDTO<Object> add(@Valid @RequestBody SensitiveWordCreateDto body, HttpServletRequest request) {
        User admin = AuthUtil.requireUser(request);
        sensitiveWordService.add(body.getWord(), admin.getId());
        return ResultDTO.okOf();
    }

    @DeleteMapping("/{id}")
    @AdminOperation(value = "delete_sensitive_word", target = "sensitive_word", targetIdIndex = 0)
    public ResultDTO<Object> delete(@PathVariable("id") long id) {
        sensitiveWordService.delete(id);
        return ResultDTO.okOf();
    }
}
