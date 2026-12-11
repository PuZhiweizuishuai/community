package com.buguagaoshu.community.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * @author Pu Zhiwei {@literal puzhiweipuzhiwei@foxmail.com}
 * create          2019-08-16 14:22
 * 返回页码信息
 *
 * <p>{@link #pages} / showPrevious / showFirstPage / showNext / showEndPage 是早期服务端
 * 渲染分页条时留下的字段。当前前端只依赖 currentPage / totalPage / allCount，
 * 这几个字段为兼容已发布的前端版本继续返回，不再新增使用方。
 */
@Data
public class PaginationDto<T> {
    private List<T> data;
    private boolean showPrevious;
    private boolean showFirstPage;
    private boolean showNext;
    private boolean showEndPage;
    private long totalPage = 1;
    private long currentPage;
    private long nowPage = 1;
    private long allCount;
    private String search;
    /** 游标分页：下一页游标，null 表示没有更多数据 */
    private String nextCursor;
    private List<Long> pages = new ArrayList<>();

    public void setPagination(long totalPage, long page, long size) {
        nowPage = page;
        this.totalPage = totalPage;
        // 当前页前后各 3 页的页码窗口
        pages.add(page);
        for (int i = 1; i <= 3; i++) {
            if (page - i > 0) {
                pages.add(0, page - i);
            }
            if (page + i <= totalPage) {
                pages.add(page + i);
            }
        }

        // 是否展示上一页
        if (page == 1) {
            showPrevious = false;
        } else {
            showPrevious = true;
        }
        // 是否展示下一页
        if (page == totalPage) {
            showNext = false;
        } else {
            showNext = true;
        }
        // 页码窗口未包含首页时需要单独展示首页入口
        if (pages.contains(1)) {
            showFirstPage = false;
        } else {
            showFirstPage = true;
        }
        // 页码窗口未包含末页时需要单独展示末页入口
        if (pages.contains(totalPage)) {
            showEndPage = false;
        } else {
            showEndPage = true;
        }
    }
}
