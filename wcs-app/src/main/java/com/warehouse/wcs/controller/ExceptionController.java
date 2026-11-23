package com.warehouse.wcs.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.warehouse.wcs.context.UserContext;
import com.warehouse.wcs.entity.TaskExceptionEntity;
import com.warehouse.wcs.service.exception.ExceptionService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 异常中心接口（P2-1 / P2-2 对外出口）。
 *
 * <p>列表 + 详情 + 可用处置动作 + 处置。处置动作列表由 SPI 实现决定，
 * 新增一种处置方式前端无需改动。</p>
 */
@RestController
@RequestMapping("/api/exceptions")
public class ExceptionController {

    private final ExceptionService exceptionService;

    public ExceptionController(ExceptionService exceptionService) {
        this.exceptionService = exceptionService;
    }

    /** 异常单分页列表（默认按 id 倒序，total 为符合筛选条件的真实总数） */
    @GetMapping
    public Map<String, Object> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String taskNo,
            @RequestParam(required = false) String positionCode,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "15") int size,
            @RequestParam(defaultValue = "0") int limit) {
        try {
            // limit 为旧版兼容参数：调用方仍在传时以它为准，否则使用 page/size
            int effectiveSize = limit > 0 ? limit : size;
            Page<TaskExceptionEntity> result = exceptionService.listPage(
                    status, type, taskNo, positionCode, page, effectiveSize);
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("total", result.getTotal());
            data.put("rows", result.getRecords());
            data.put("page", result.getCurrent());
            data.put("size", result.getSize());
            data.put("openCount", exceptionService.countOpen());
            data.put("resolvedCount", exceptionService.countResolved());
            data.put("closedCount", exceptionService.countClosed());
            return ok(data, null);
        } catch (Exception e) {
            return fail("查询异常单失败: " + e.getMessage());
        }
    }

    /** 待处置数量（顶栏徽标用） */
    @GetMapping("/summary")
    public Map<String, Object> summary() {
        try {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("openCount", exceptionService.countOpen());
            return ok(data, null);
        } catch (Exception e) {
            return fail("统计异常单失败: " + e.getMessage());
        }
    }

    /** 异常单详情 */
    @GetMapping("/{exceptionNo}")
    public Map<String, Object> detail(@PathVariable("exceptionNo") String exceptionNo) {
        TaskExceptionEntity entity = exceptionService.getByNo(exceptionNo);
        if (entity == null) {
            return fail("异常单不存在: " + exceptionNo);
        }
        return ok(entity, null);
    }

    /** 该异常单当前可用的处置动作（由 SPI 实现自注册） */
    @GetMapping("/{exceptionNo}/actions")
    public Map<String, Object> actions(@PathVariable("exceptionNo") String exceptionNo) {
        try {
            return ok(exceptionService.availableActions(exceptionNo), null);
        } catch (Exception e) {
            return fail(e.getMessage());
        }
    }

    /** 执行处置 */
    @PostMapping("/{exceptionNo}/resolve")
    public Map<String, Object> resolve(@PathVariable("exceptionNo") String exceptionNo,
                                       @RequestParam("action") String action,
                                       @RequestParam(value = "params", required = false) String params) {
        try {
            TaskExceptionEntity entity = exceptionService.resolve(exceptionNo, action, params, UserContext.get());
            return ok(entity, "处置已执行: " + action);
        } catch (Exception e) {
            return fail("处置失败: " + e.getMessage());
        }
    }

    /** 批量关闭（仅归档，不执行处置动作；单次上限 200 单） */
    @PostMapping("/batch-close")
    public Map<String, Object> batchClose(@RequestBody Map<String, Object> body) {
        Object raw = body == null ? null : body.get("exceptionNos");
        if (!(raw instanceof List) || ((List<?>) raw).isEmpty()) {
            return fail("未选择要关闭的异常单");
        }
        List<?> list = (List<?>) raw;
        if (list.size() > 200) {
            return fail("单次最多关闭 200 单，请分批操作");
        }
        List<String> exceptionNos = new ArrayList<>();
        for (Object item : list) {
            if (item != null && !String.valueOf(item).trim().isEmpty()) {
                exceptionNos.add(String.valueOf(item).trim());
            }
        }
        if (exceptionNos.isEmpty()) {
            return fail("未选择要关闭的异常单");
        }
        try {
            Map<String, Object> result = exceptionService.closeBatch(exceptionNos, UserContext.get());
            int closed = result.get("closedCount") instanceof Number ? ((Number) result.get("closedCount")).intValue() : 0;
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> skipped =
                    (List<Map<String, Object>>) result.getOrDefault("skipped", Collections.emptyList());
            String message = closed > 0
                    ? "已关闭 " + closed + " 单" + (skipped.isEmpty() ? "" : "，跳过 " + skipped.size() + " 单")
                    : "没有可关闭的异常单";
            return ok(result, message);
        } catch (Exception e) {
            return fail("批量关闭失败: " + e.getMessage());
        }
    }

    private Map<String, Object> ok(Object data, String message) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("success", true);
        r.put("message", message);
        r.put("data", data);
        return r;
    }

    private Map<String, Object> fail(String message) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("success", false);
        r.put("message", message);
        return r;
    }
}
