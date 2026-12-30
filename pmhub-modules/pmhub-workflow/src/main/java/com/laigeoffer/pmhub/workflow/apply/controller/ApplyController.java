package com.laigeoffer.pmhub.workflow.apply.controller;

import com.laigeoffer.pmhub.base.security.annotation.RequiresPermissions;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.laigeoffer.pmhub.base.core.core.controller.BaseController;
import com.laigeoffer.pmhub.base.core.core.domain.R;
import com.laigeoffer.pmhub.base.core.core.page.TableDataInfo;
import com.laigeoffer.pmhub.base.core.utils.poi.ExcelUtil;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.ApplyQueryDTO;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.ApplySaveDTO;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.ApplySubmitDTO;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.ApproveDTO;
import com.laigeoffer.pmhub.workflow.apply.domain.vo.ApplyDashboardVO;
import com.laigeoffer.pmhub.workflow.apply.domain.vo.ApplyExportVO;
import com.laigeoffer.pmhub.workflow.apply.domain.vo.ApplyVO;
import com.laigeoffer.pmhub.workflow.apply.domain.vo.TimelineVO;
import com.laigeoffer.pmhub.workflow.apply.service.IApplyService;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletResponse;
import javax.validation.Valid;
import java.util.List;

/**
 * 项目申报与三级审批接口。
 * <p>
 * 一共 12 个，前端分四个页面就够了：
 * 我的申报（page / save / submit）、待办审批（todo / approve / reject）、
 * 申报详情（{id} / timeline）、提交弹窗（approver-candidates）。
 * <p>
 * 这里没加 @RequiresPermissions：角色控制已经落在 Service 里
 * （能看什么范围、能不能审这一级都是按角色算的），
 * 再加一层菜单权限串，测试时还得先去配菜单，反而挡路。
 *
 * @author pmhub
 */
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/workflow/apply")
public class ApplyController extends BaseController {

    private final IApplyService applyService;

    /**
     * 保存草稿。有 id 是改，没 id 是新建。
     */
    @RequiresPermissions("workflow:apply:submit")
    @PostMapping("/save")
    public R<String> save(@Valid @RequestBody ApplySaveDTO dto) {
        // 不能写 R.ok(id)。R 里 ok(String msg) 和 ok(T data) 并存，
        // 传一个 String 会命中 ok(String msg)，id 落到 msg 上、data 为 null，
        // 前端拿不到 id 就没法接着提交。必须用两参数版本。
        return R.ok("操作成功", applyService.save(dto));
    }

    /**
     * 提交，进入第一级审批。审批人由流程配置决定，body 可为空。
     */
    @RequiresPermissions("workflow:apply:submit")
    @PostMapping("/{id}/submit")
    public R<Void> submit(@PathVariable String id, @RequestBody(required = false) ApplySubmitDTO dto) {
        applyService.submit(id, dto == null ? new ApplySubmitDTO() : dto);
        return R.ok();
    }

    /**
     * 通过当前这一级。
     */
    @RequiresPermissions("workflow:apply:approve")
    @PostMapping("/{id}/approve")
    public R<Void> approve(@PathVariable String id, @RequestBody(required = false) ApproveDTO dto) {
        applyService.approve(id, dto);
        return R.ok();
    }

    /**
     * 驳回，退回申请人。必须写原因。
     */
    @RequiresPermissions("workflow:apply:approve")
    @PostMapping("/{id}/reject")
    public R<Void> reject(@PathVariable String id, @Valid @RequestBody ApproveDTO dto) {
        applyService.reject(id, dto);
        return R.ok();
    }

    /**
     * 申请人撤回，退回草稿。
     */
    @RequiresPermissions("workflow:apply:submit")
    @PostMapping("/{id}/withdraw")
    public R<Void> withdraw(@PathVariable String id) {
        applyService.withdraw(id);
        return R.ok();
    }

    /**
     * 删除申报记录：申请人可删除自己的草稿或被驳回单据。
     */
    @RequiresPermissions("workflow:apply:submit")
    @DeleteMapping("/{id}")
    public R<Void> remove(@PathVariable String id) {
        applyService.remove(id);
        return R.ok();
    }

    /**
     * 申报列表。能看到什么范围，由登录人角色决定。
     */
    @GetMapping("/page")
    public TableDataInfo page(ApplyQueryDTO query) {
        IPage<ApplyVO> page = applyService.page(query);
        return buildTable(page);
    }

    // 申报列表导出已迁移到 workflow 异步任务：POST /workflow/async-task/apply/export

    /**
     * 我的待办：卡在我手上、等我审的。
     */
    @GetMapping("/todo")
    public TableDataInfo todo(ApplyQueryDTO query) {
        IPage<ApplyVO> page = applyService.todo(query);
        return buildTable(page);
    }

    /**
     * 待办数量，首页红点用。
     */
    @GetMapping("/todo-count")
    public R<Integer> todoCount() {
        return R.ok(applyService.countTodo());
    }

    /**
     * 首页工作台。
     * <p>
     * 把首页要的指标、两张图的数据、最近 5 条申报合成一个接口返回。
     * 首页要是分成四五个请求，用户看到的会是一块一块跳出来的数字。
     */
    @GetMapping("/dashboard")
    public R<ApplyDashboardVO> dashboard() {
        return R.ok(applyService.dashboard());
    }

    /**
     * 申报详情。
     */
    @GetMapping("/{id}")
    public R<ApplyVO> detail(@PathVariable String id) {
        return R.ok(applyService.detail(id));
    }

    /**
     * 草稿或历史单据的动态表单结构。优先返回快照，没有快照时取当前启用类型的 schema。
     */
    @GetMapping("/{id}/form-schema")
    public R<List<com.laigeoffer.pmhub.workflow.apply.domain.dto.FormFieldDTO>> formSchema(@PathVariable String id) {
        return R.ok(applyService.formSchema(id));
    }

    /**
     * 审批轨迹。包含被跳过的节点和驳回重交的历史轮次。
     */
    @GetMapping("/{id}/timeline")
    public R<List<TimelineVO>> timeline(@PathVariable String id) {
        return R.ok(applyService.timeline(id));
    }

    /**
     * 分页对象转成本项目统一的 TableDataInfo。
     */
    private TableDataInfo buildTable(IPage<ApplyVO> page) {
        TableDataInfo data = new TableDataInfo(page.getRecords(), (int) page.getTotal());
        data.setCode(200);
        data.setMsg("查询成功");
        return data;
    }
}
