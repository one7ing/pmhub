package com.laigeoffer.pmhub.project.controller;

import com.laigeoffer.pmhub.base.security.annotation.RequiresPermissions;

import com.github.pagehelper.PageInfo;
import com.laigeoffer.pmhub.base.core.core.domain.AjaxResult;
import com.laigeoffer.pmhub.project.domain.dto.ExpenseSaveDTO;
import com.laigeoffer.pmhub.project.domain.vo.budget.ExpenseVO;
import com.laigeoffer.pmhub.project.enums.ProjectExpenseItemEnum;
import com.laigeoffer.pmhub.project.service.IProjectExpenseService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 项目经费接口。
 * <p>
 * 只有「预算总额 + 支出流水」，没有科目预算表——科目是固定五类，
 * 建表等于给每个项目复制五行常量，见 pmhub_project_expense 的注释。
 *
 * @author pmhub
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/project/expense")
public class ProjectExpenseController {

    private final IProjectExpenseService expenseService;

    /** 支出科目字典 */
    @RequiresPermissions("project:expense:list")
    @GetMapping("/items")
    public AjaxResult items() {
        List<Map<String, String>> list = new ArrayList<>();
        for (ProjectExpenseItemEnum item : ProjectExpenseItemEnum.values()) {
            Map<String, String> row = new LinkedHashMap<>();
            row.put("code", item.getCode());
            row.put("label", item.getLabel());
            list.add(row);
        }
        return AjaxResult.success(list);
    }

    /** 经费汇总：预算、已支出、剩余、执行率、分科目 */
    @RequiresPermissions("project:expense:list")
    @GetMapping("/summary")
    public AjaxResult summary(@RequestParam String projectId) {
        return AjaxResult.success(expenseService.summary(projectId));
    }

    /** 支出分页 */
    @RequiresPermissions("project:expense:list")
    @GetMapping("/page")
    public AjaxResult page(@RequestParam(defaultValue = "1") int pageNum,
                           @RequestParam(defaultValue = "10") int pageSize,
                           @RequestParam(required = false) String projectId,
                           @RequestParam(required = false) String itemCode) {
        PageInfo<ExpenseVO> page = expenseService.page(pageNum, pageSize, projectId, itemCode);
        return AjaxResult.success()
                .put("rows", page.getList())
                .put("total", page.getTotal());
    }

    /** 登记支出 */
    @RequiresPermissions("project:expense:add")
    @RequestMapping(value = "/add", method = RequestMethod.POST)
    public AjaxResult add(@RequestBody ExpenseSaveDTO dto) {
        return AjaxResult.success("登记成功", expenseService.add(dto));
    }

    /** 删除支出，只有本人登记且项目未结题时可以删 */
    @RequiresPermissions("project:expense:delete")
    @RequestMapping(value = "/delete", method = RequestMethod.POST)
    public AjaxResult delete(@RequestParam String id) {
        expenseService.delete(id);
        return AjaxResult.success("已删除");
    }

    /** 预算汇总 KPI（跨项目，按数据范围） */
    @RequiresPermissions("project:expense:list")
    @GetMapping("/overview")
    public AjaxResult overview() {
        return AjaxResult.success(expenseService.overview());
    }

    /** 按项目聚合的预算汇总分页 */
    @RequiresPermissions("project:expense:list")
    @GetMapping("/page-by-project")
    public AjaxResult pageByProject(@RequestParam(defaultValue = "1") int pageNum,
                                    @RequestParam(defaultValue = "10") int pageSize,
                                    @RequestParam(required = false) String keyword,
                                    @RequestParam(required = false) Long collegeId) {
        PageInfo<com.laigeoffer.pmhub.project.domain.vo.budget.BudgetProjectVO> page =
                expenseService.pageByProject(pageNum, pageSize, keyword, collegeId);
        return AjaxResult.success()
                .put("rows", page.getList())
                .put("total", page.getTotal())
                .put("pageNum", page.getPageNum())
                .put("pageSize", page.getPageSize());
    }
}
