package com.laigeoffer.pmhub.workflow.apply.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.laigeoffer.pmhub.base.core.constant.SecurityConstants;
import com.laigeoffer.pmhub.base.core.core.domain.R;
import com.laigeoffer.pmhub.base.core.core.domain.model.LoginUser;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import com.laigeoffer.pmhub.base.security.utils.SecurityUtils;
import com.laigeoffer.pmhub.workflow.apply.domain.ApprovalFlowNode;
import com.laigeoffer.pmhub.workflow.apply.domain.ApprovalNode;
import com.laigeoffer.pmhub.workflow.apply.domain.ProjectApply;
import com.laigeoffer.pmhub.workflow.notify.domain.NotifyOutbox;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.ApplyQueryDTO;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.ApplySaveDTO;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.ApplyScope;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.ApplySubmitDTO;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.ApproveDTO;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.FormFieldDTO;
import com.laigeoffer.pmhub.workflow.apply.domain.vo.ApplyDashboardVO;
import com.laigeoffer.pmhub.workflow.apply.domain.vo.ApplyExportVO;
import com.laigeoffer.pmhub.workflow.apply.domain.vo.ApplyVO;
import com.laigeoffer.pmhub.workflow.apply.domain.vo.CountItemVO;
import com.laigeoffer.pmhub.workflow.apply.domain.vo.TimelineVO;
import com.laigeoffer.pmhub.workflow.apply.enums.PostActionEnum;
import com.laigeoffer.pmhub.workflow.apply.remote.ProjectFeignService;
import com.laigeoffer.pmhub.workflow.apply.remote.dto.BudgetAdjustResultVO;
import com.laigeoffer.pmhub.workflow.apply.enums.ApplyEventEnum;
import com.laigeoffer.pmhub.workflow.apply.enums.ApplyStatusEnum;
import com.laigeoffer.pmhub.workflow.apply.enums.NodeHandleStatusEnum;
import com.laigeoffer.pmhub.workflow.apply.enums.NodeStatusEnum;
import com.laigeoffer.pmhub.workflow.apply.support.ApprovalNodeStatusResolver;
import com.laigeoffer.pmhub.workflow.notify.enums.NotifyOutboxStatusEnum;
import com.laigeoffer.pmhub.workflow.apply.mapper.ApprovalNodeMapper;
import com.laigeoffer.pmhub.workflow.notify.mapper.NotifyOutboxMapper;
import com.laigeoffer.pmhub.workflow.apply.mapper.ProjectApplyMapper;
import com.laigeoffer.pmhub.workflow.apply.service.ApplyApprovalService;
import com.laigeoffer.pmhub.workflow.apply.service.ApplyFileService;
import com.laigeoffer.pmhub.workflow.apply.service.ApplyFormService;
import com.laigeoffer.pmhub.workflow.apply.service.ApplyScopeResolver;
import com.laigeoffer.pmhub.workflow.apply.service.IApplyService;
import com.laigeoffer.pmhub.workflow.apply.service.IApprovalFlowService;
import com.laigeoffer.pmhub.workflow.apply.support.ApplyFormContext;
import com.laigeoffer.pmhub.workflow.apply.support.FormSchemaCodec;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 申报的查询、编辑与工作台。
 * <p>
 * 这个类原来有 846 行，把「保存草稿 / 审批流转 / 数据范围 / 查询拼装」全揉在一起。
 * 答辩前拆成三块，各管一件事：
 * <ul>
 *   <li>{@link ApplyApprovalService} —— 提交、通过、驳回、撤回的事务模板和状态机调用</li>
 *   <li>{@link ApplyScopeResolver} —— 谁能看哪些单子（列表、详情、首页共用一套口径）</li>
 *   <li>本类 —— 草稿读写、列表/详情/轨迹查询、首页统计</li>
 * </ul>
 * 拆的依据不是"行数太多"，而是事务边界不同：
 * 流转必须在一个事务里改节点 + 推主表，查询根本不该有事务。
 *
 * @author pmhub
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ApplyServiceImpl implements IApplyService {

    /** 申报编号前缀 */
    private static final String APPLY_NO_PREFIX = "SB";

    private final ProjectApplyMapper applyMapper;
    private final ApprovalNodeMapper nodeMapper;
    // 首页要统计「通知待发/待人工」，直接查发件箱表，不经过发件箱 Service，
    // 免得两个 Service 互相依赖
    private final NotifyOutboxMapper notifyOutboxMapper;
    private final IApprovalFlowService approvalFlowService;
    /** 审批流转：提交/通过/驳回/撤回 */
    private final ApplyApprovalService approvalService;
    /** 申报附件：上传/绑定/下载 */
    private final ApplyFileService applyFileService;
    /** 数据范围与查看权限 */
    private final ApplyScopeResolver scopeResolver;
    /** 通用动态表单校验与字段映射 */
    private final ApplyFormService applyFormService;
    /** 表单 JSON 编解码，详情兜底 schema 快照用 */
    private final FormSchemaCodec formSchemaCodec;
    /** 查询预算申报的预算落地记录 */
    private final ProjectFeignService projectFeignService;

    // ==================================================================
    // 保存 / 提交
    // ==================================================================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public String save(ApplySaveDTO dto) {
        // 入参整体为空时直接拦掉
        if (dto == null) {
            throw new ServiceException("保存参数不能为空");
        }
        LoginUser me = currentLoginUser();
        // 没有 id 是新建草稿
        if (StringUtils.isBlank(dto.getId())) {
            return createDraft(dto, me);
        }
        return updateDraft(dto, me);
    }

    private String createDraft(ApplySaveDTO dto, LoginUser me) {
        ProjectApply apply = new ProjectApply();
        apply.setApplyNo(nextApplyNo());
        apply.setLeaderId(me.getUserId());
        apply.setLeaderName(me.getNickName());
        // 草稿状态。注意这里不是直接用枚举名，而是走枚举拿 code，避免手写字符串写错
        apply.setStatus(ApplyStatusEnum.DRAFT.getCode());
        apply.setRound(1);
        apply.setVersion(0);
        apply.setDeleted(0);
        apply.setCreatedBy(me.getUsername());
        apply.setCreatedTime(new Date());
        apply.setUpdatedBy(me.getUsername());
        apply.setUpdatedTime(new Date());
        // 校验动态表单并生成通用列和项目申报兼容列
        ApplyFormContext context = applyFormService.prepareForSave(dto, null, me);
        applyFormContext(context, apply);
        applyMapper.insert(apply);
        // 按 upload 字段分组绑定附件，兼容旧 attachmentIds
        applyFileService.bindFilesWithFields(apply.getId(), context.getAttachmentIds(),
                context.getUploadFieldFiles());
        return apply.getId();
    }

    private String updateDraft(ApplySaveDTO dto, LoginUser me) {
        ProjectApply apply = requireApply(dto.getId());
        if (!Objects.equals(me.getUserId(), apply.getLeaderId())) {
            throw new ServiceException("只能修改自己提交的申报");
        }
        // 只有草稿和被驳回的单子能改。审批中的单子改了，审批人看到的就不是他审的那份了
        String status = apply.getStatus();
        if (!ApplyStatusEnum.DRAFT.getCode().equals(status)
                && !ApplyStatusEnum.REJECTED.getCode().equals(status)) {
            ApplyStatusEnum statusEnum = ApplyStatusEnum.of(status);
            throw new ServiceException("当前是【" + (statusEnum == null ? status : statusEnum.getLabel())
                    + "】，不能修改。如需修改请先撤回");
        }
        // 按审批类型重新校验动态表单，修改时不允许切换类型
        ApplyFormContext context = applyFormService.prepareForSave(dto, apply, me);
        applyFormContext(context, apply);
        apply.setUpdatedBy(me.getUsername());
        apply.setUpdatedTime(new Date());
        applyMapper.updateById(apply);
        // 重新绑定表单中保留的附件，多出来的旧附件按全量覆盖清理
        applyFileService.bindFilesWithFields(apply.getId(), context.getAttachmentIds(),
                context.getUploadFieldFiles());
        return apply.getId();
    }

    /**
     * 把通用表单上下文写入实体，统一处理通用列与兼容列。
     */
    private void applyFormContext(ApplyFormContext context, ProjectApply apply) {
        // 通用列：类型、标题、表单值、表单结构快照
        apply.setTypeCode(context.getFlowKey());
        apply.setTitle(context.getTitle());
        apply.setFormData(context.getFormDataJson());
        apply.setFormSchemaSnapshot(context.getFormSchemaSnapshot());
        // 项目申报兼容列，其他类型保持为空
        apply.setProjectName(context.getProjectName());
        apply.setDescription(context.getDescription());
        apply.setCollegeId(context.getCollegeId());
        apply.setCollegeName(context.getCollegeName());
        apply.setBudget(context.getBudget());
        apply.setBeginTime(context.getBeginTime());
        apply.setEndTime(context.getEndTime());
        apply.setAttachmentIds(context.getAttachmentIds());
        // 预算申报关联项目快照
        apply.setBizProjectId(context.getBizProjectId());
        apply.setBizProjectName(context.getBizProjectName());
    }

    @Override
    public void submit(String id, ApplySubmitDTO dto) {
        approvalService.submit(id, dto);
    }

    @Override
    public void approve(String id, ApproveDTO dto) {
        approvalService.approve(id, dto);
    }

    @Override
    public void reject(String id, ApproveDTO dto) {
        approvalService.reject(id, dto);
    }

    @Override
    public void withdraw(String id) {
        approvalService.withdraw(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void remove(String id) {
        // 公共入口只负责取当前登录人，具体校验和删除放在包内方法里，便于单测直接覆盖
        remove(id, currentLoginUser());
    }

    /**
     * 按登录人删除申报记录：只允许申请人删除草稿或已驳回的单据。
     *
     * @param id 申报单 id
     * @param me 当前登录人
     */
    void remove(String id, LoginUser me) {
        // 入参为空直接拒绝，避免执行无意义的锁查询
        if (StringUtils.isBlank(id)) {
            throw new ServiceException("申报单 id 不能为空");
        }
        // 先锁主表行，防止删除时并发提交或审批
        ProjectApply apply = applyMapper.selectByIdForUpdate(id);
        // 单据不存在或已逻辑删除时统一提示不存在
        if (apply == null) {
            throw new ServiceException("申报单不存在");
        }
        // 只能删除自己的申报，审批人或其他管理员不能替申请人删除
        if (!Objects.equals(me.getUserId(), apply.getLeaderId())) {
            throw new ServiceException("只能删除自己的申报");
        }
        // 审批中和已通过的单据涉及审批留痕与落地结果，不允许删除
        String status = apply.getStatus();
        if (!ApplyStatusEnum.DRAFT.getCode().equals(status)
                && !ApplyStatusEnum.REJECTED.getCode().equals(status)) {
            ApplyStatusEnum statusEnum = ApplyStatusEnum.of(status);
            throw new ServiceException("当前是【" + (statusEnum == null ? status : statusEnum.getLabel())
                    + "】，不能删除");
        }
        // 先清理该单据名下的附件，再逻辑删除主表，保留数据库行用于审计追溯
        applyFileService.deleteByApplyId(id);
        applyMapper.deleteById(id);
    }

    // ==================================================================
    // 查询
    // ==================================================================

    @Override
    public IPage<ApplyVO> page(ApplyQueryDTO query) {
        IPage<ApplyVO> page = applyMapper.selectApplyPage(query.build(), query, scopeResolver.resolve(), null);
        fillLabels(page);
        return page;
    }

    @Override
    public List<ApplyExportVO> export(ApplyQueryDTO query) {
        // 导出不分页：把分页参数抹掉，复用列表查询和数据范围，
        // 保证"页面上能看到的"和"导出来的"永远是同一批数据
        query.setPageNum(null);
        query.setPageSize(null);
        IPage<ApplyVO> page = applyMapper.selectApplyPage(query.build(), query, scopeResolver.resolve(), null);
        fillLabels(page);

        List<ApplyExportVO> rows = new ArrayList<>(page.getRecords().size());
        SimpleDateFormat timeFmt = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        for (ApplyVO vo : page.getRecords()) {
            ApplyExportVO row = new ApplyExportVO();
            row.setApplyNo(vo.getApplyNo());
            // 通用列：标题与类型，预算单据额外导出关联项目
            row.setTitle(vo.getTitle());
            row.setTypeName(vo.getTypeName());
            row.setBizProjectName(vo.getBizProjectName());
            // 兼容列：项目申报原字段保留
            row.setProjectName(vo.getProjectName());
            row.setCollegeName(vo.getCollegeName());
            row.setLeaderName(vo.getLeaderName());
            row.setBudget(vo.getBudget());
            row.setStatusLabel(vo.getStatusLabel());
            row.setSubmittedTime(vo.getSubmittedTime() == null ? "" : timeFmt.format(vo.getSubmittedTime()));
            row.setFinishedTime(vo.getFinishedTime() == null ? "" : timeFmt.format(vo.getFinishedTime()));
            rows.add(row);
        }
        return rows;
    }

    @Override
    public IPage<ApplyVO> todo(ApplyQueryDTO query) {
        LoginUser me = currentLoginUser();
        // 待办口径：本轮当前节点且本人快照行 status=0，由列表 SQL 的 EXISTS 与标量子查询保证
        IPage<ApplyVO> page = applyMapper.selectApplyPage(query.build(), query, null, me.getUserId());
        fillLabels(page);
        return page;
    }

    @Override
    public ApplyVO detail(String id) {
        LoginUser me = currentLoginUser();
        ProjectApply apply = requireApply(id);
        scopeResolver.checkReadable(apply, me);

        ApplyVO vo = applyMapper.selectApplyDetail(id);
        if (vo == null) {
            throw new ServiceException("申报单不存在");
        }
        vo.setFiles(applyFileService.listByApplyId(id));
        // 详情补通用表单值与表单结构快照，历史单据没有快照时用当前配置兜底
        vo.setFormData(applyFormService.readApplyFormData(apply));
        if (StringUtils.isBlank(vo.getFormSchemaSnapshot())) {
            vo.setFormSchemaSnapshot(formSchemaCodec.writeSchema(applyFormService.schemaFor(apply)));
        }
        fillLabel(vo);
        // 预算申报详情补充落地记录，project 服务不可用时不影响详情本身展示
        if (PostActionEnum.UPDATE_PROJECT_BUDGET.getCode().equals(vo.getPostAction())) {
            try {
                R<BudgetAdjustResultVO> adjustResult = projectFeignService.getBudgetAdjust(id, SecurityConstants.INNER);
                if (adjustResult != null && adjustResult.getData() != null) {
                    vo.setBudgetAdjust(adjustResult.getData());
                }
            } catch (Exception e) {
                log.warn("[预算落地] 申报单 {} 查询预算落地记录失败，详情按未落地展示：{}", id, e.getMessage());
            }
        }
        // 详情页通过/驳回按钮只看快照口径：当前轮、当前节点、本人行 status=0
        boolean pending = ApplyStatusEnum.PENDING.getCode().equals(apply.getStatus());
        ApprovalNode myRow = null;
        if (pending && StringUtils.isNotBlank(apply.getCurrentNode())) {
            int round = apply.getRound() == null ? 1 : apply.getRound();
            myRow = nodeMapper.selectCurrentUserRow(apply.getId(), round,
                    apply.getCurrentNode(), me.getUserId());
        }
        vo.setMyTaskStatus(myRow == null ? null : myRow.getStatus());
        vo.setCanApprove(myRow != null && myRow.getStatus() != null
                && myRow.getStatus() == NodeHandleStatusEnum.PENDING.getCode());
        return vo;
    }

    @Override
    public List<FormFieldDTO> formSchema(String id) {
        // 表单结构只给能查看该申报单的人
        LoginUser me = currentLoginUser();
        ProjectApply apply = requireApply(id);
        scopeResolver.checkReadable(apply, me);
        return applyFormService.schemaFor(apply);
    }

    @Override
    public List<TimelineVO> timeline(String id) {
        LoginUser me = currentLoginUser();
        ProjectApply apply = requireApply(id);
        scopeResolver.checkReadable(apply, me);

        // 时间线一人一行，按轮次、级别、节点内顺序排列；旧轮次完整保留
        List<ApprovalNode> nodes = nodeMapper.selectByApplyOrdered(id);
        if (nodes == null || nodes.isEmpty()) {
            return Collections.emptyList();
        }
        // 按 round + seq 分组，用于计算每个节点的整体状态
        Map<String, List<ApprovalNode>> groups = new LinkedHashMap<>();
        for (ApprovalNode node : nodes) {
            String key = node.getRound() + "-" + node.getSeq();
            groups.computeIfAbsent(key, k -> new ArrayList<>()).add(node);
        }

        List<TimelineVO> result = new ArrayList<>(nodes.size());
        for (ApprovalNode node : nodes) {
            String key = node.getRound() + "-" + node.getSeq();
            NodeStatusEnum nodeStatus = ApprovalNodeStatusResolver.derive(groups.get(key));
            TimelineVO vo = new TimelineVO();
            vo.setRound(node.getRound());
            vo.setSeq(node.getSeq());
            vo.setNodeCode(node.getNodeCode());
            vo.setNodeName(node.getNodeName());
            vo.setMultiMode(node.getMultiMode());
            vo.setApproverOrder(node.getApproverOrder());
            vo.setApproverId(node.getApproverId());
            vo.setApproverName(node.getApproverName());
            vo.setStatus(node.getStatus());
            vo.setStatusLabel(handleStatusLabel(node.getStatus()));
            vo.setNodeStatus(nodeStatus.getCode());
            vo.setNodeStatusLabel(nodeStatus.getLabel());
            vo.setComment(node.getComment());
            vo.setHandleTime(node.getHandleTime());
            vo.setCreatedTime(node.getCreatedTime());
            result.add(vo);
        }
        return result;
    }

    @Override
    public int countTodo() {
        return nodeMapper.countTodoByApprover(currentLoginUser().getUserId());
    }

    // ==================================================================
    // 内部方法
    // ==================================================================

    private ProjectApply requireApply(String id) {
        if (StringUtils.isBlank(id)) {
            throw new ServiceException("申报单 id 不能为空");
        }
        ProjectApply apply = applyMapper.selectById(id);
        if (apply == null) {
            throw new ServiceException("申报单不存在");
        }
        return apply;
    }

    private LoginUser currentLoginUser() {
        LoginUser me = SecurityUtils.getLoginUser();
        if (me == null || me.getUserId() == null) {
            throw new ServiceException("登录已失效，请重新登录");
        }
        return me;
    }

    /**
     * 生成申报编号：SB + 日期 + 4 位流水。
     * <p>
     * 取当天最大编号 +1。并发提交时可能算出一样的号，
     * 由 apply_no 的唯一索引兜底——第二个插入直接失败，不会写进脏数据。
     * 真要支撑高并发提交，得换成独立序列表或 Redis 自增，
     * 这个场景（学院级申报，量很小）用 max+1 够用。
     */
    private String nextApplyNo() {
        String prefix = APPLY_NO_PREFIX + new SimpleDateFormat("yyyyMMdd").format(new Date());
        String max = applyMapper.selectMaxApplyNoOfDay(prefix);
        int seq = 1;
        if (StringUtils.isNotBlank(max) && max.length() > prefix.length()) {
            try {
                seq = Integer.parseInt(max.substring(prefix.length())) + 1;
            } catch (NumberFormatException e) {
                log.warn("[申报编号] 解析历史编号失败：{}", max);
            }
        }
        return prefix + String.format("%04d", seq);
    }

    
    private void fillLabels(IPage<ApplyVO> page) {
        if (page == null || page.getRecords() == null) {
            return;
        }
        // 同一页可能有多个审批类型，按 flowKey 缓存节点配置，避免循环里逐行查库
        Map<String, java.util.Map<String, ApprovalFlowNode>> flowNodes = new HashMap<>();
        for (ApplyVO vo : page.getRecords()) {
            String flowKey = StringUtils.isBlank(vo.getTypeCode())
                    ? IApprovalFlowService.FLOW_PROJECT_APPLY : vo.getTypeCode();
            java.util.Map<String, ApprovalFlowNode> nodes =
                    flowNodes.computeIfAbsent(flowKey, key -> approvalFlowService.nodeMap(key));
            fillLabel(vo, nodes);
        }
    }

    private void fillLabel(ApplyVO vo) {
        String flowKey = StringUtils.isBlank(vo.getTypeCode())
                ? IApprovalFlowService.FLOW_PROJECT_APPLY : vo.getTypeCode();
        fillLabel(vo, approvalFlowService.nodeMap(flowKey));
    }

    /**
     * 补两个展示字段：状态中文名、当前节点中文名。
     * <p>
     * 状态只有「审批中」一个值，所以具体的"待学院审核"要靠 current_node 去配置里取名称拼出来。
     * 节点被删掉了（配置改动）就用通用文案兜底，不至于给用户看一坨编码。
     */
    private void fillLabel(ApplyVO vo, java.util.Map<String, ApprovalFlowNode> nodes) {
        ApplyStatusEnum status = ApplyStatusEnum.of(vo.getStatus());
        ApprovalFlowNode node = vo.getCurrentNode() == null ? null : nodes.get(vo.getCurrentNode());
        // 历史单据没有 type_code 时按项目申报兜底展示
        if (StringUtils.isBlank(vo.getTypeCode())) {
            vo.setTypeCode(IApprovalFlowService.FLOW_PROJECT_APPLY);
        }
        // 历史单据标题为空时用项目名或类型名兜底，避免列表出现空标题
        if (StringUtils.isBlank(vo.getTitle())) {
            if (StringUtils.isNotBlank(vo.getProjectName())) {
                vo.setTitle(vo.getProjectName());
            } else if (StringUtils.isNotBlank(vo.getTypeName())) {
                vo.setTitle(vo.getTypeName());
            } else {
                vo.setTitle("项目申报");
            }
        }
        // 预算申报金额存在 form_data.amount，统一覆盖展示字段 budget，避免旧值 0 覆盖真实金额
        try {
            Map<String, Object> data = vo.getFormData();
            if ((data == null || data.isEmpty()) && StringUtils.isNotBlank(vo.getFormDataJson())) {
                data = formSchemaCodec.readFormData(vo.getFormDataJson());
            }
            Object amount = data == null ? null : data.get("amount");
            if (amount != null && StringUtils.isNotBlank(String.valueOf(amount).trim())) {
                vo.setBudget(new java.math.BigDecimal(String.valueOf(amount).trim()));
            }
        } catch (RuntimeException e) {
            log.warn("[申报列表] 解析预算金额失败 applyId={}", vo.getId());
        }

        if (status == ApplyStatusEnum.PENDING) {
            vo.setStatusLabel(node == null ? ApplyStatusEnum.PENDING.getLabel() : "待" + node.getNodeName());
        } else {
            vo.setStatusLabel(status == null ? vo.getStatus() : status.getLabel());
        }
        vo.setCurrentNodeName(node == null ? null : node.getNodeName());
    }

    private String handleStatusLabel(Integer status) {
        if (status == null) {
            return null;
        }
        for (NodeHandleStatusEnum item : NodeHandleStatusEnum.values()) {
            if (item.getCode() == status) {
                return item.getLabel();
            }
        }
        return String.valueOf(status);
    }

    // ==================================================================
    // 首页工作台
    // ==================================================================

    @Override
    public ApplyDashboardVO dashboard() {
        ApplyScope scope = scopeResolver.resolve();
        ApplyDashboardVO vo = new ApplyDashboardVO();

        // 状态分布只查一次 group by，四个指标从同一份结果里凑出来。
        // 不给每个指标单独 count 四次，是因为首页是登录后第一个请求，
        // 少一次往返就少一段白屏。
        List<CountItemVO> statusStats = applyMapper.countGroupByStatus(scope);
        long total = 0L;
        long draft = 0L;
        long pending = 0L;
        long approved = 0L;
        long rejected = 0L;
        for (CountItemVO item : statusStats) {
            if (item.getValue() == null) {
                continue;
            }
            total += item.getValue();
            ApplyStatusEnum status = ApplyStatusEnum.of(item.getName());
            if (status == null) {
                continue;
            }
            if (status == ApplyStatusEnum.DRAFT) {
                draft += item.getValue();
            } else if (status == ApplyStatusEnum.APPROVED) {
                approved += item.getValue();
            } else if (status == ApplyStatusEnum.REJECTED) {
                rejected += item.getValue();
            } else if (status.isPending()) {
                // 三个 PENDING_* 归成「审批中」，将来加第四级这一段不用动
                pending += item.getValue();
            }
        }
        vo.setTotal(total);
        vo.setDraft(draft);
        vo.setPending(pending);
        vo.setApproved(approved);
        vo.setRejected(rejected);
        vo.setStatusStats(statusStats);
        vo.setBudget(applyMapper.sumBudget(scope));
        // 往回看 6 个月（0~5），前端把没数据的月份补 0
        vo.setMonthStats(applyMapper.countGroupByMonth(scope, 5));

        vo.setTodoCount((long) countTodo());

        // 发件箱是运维视角，全校一张表，不按角色收窄
        vo.setOutboxWait(notifyOutboxMapper.selectCount(new LambdaQueryWrapper<NotifyOutbox>()
                .eq(NotifyOutbox::getStatus, NotifyOutboxStatusEnum.PENDING.getCode())));
        vo.setOutboxManual(notifyOutboxMapper.selectCount(new LambdaQueryWrapper<NotifyOutbox>()
                .eq(NotifyOutbox::getStatus, NotifyOutboxStatusEnum.FAILED.getCode())));

        // 最近 5 条直接复用列表查询，排序和字段拼装都不用再写一遍
        IPage<ApplyVO> recent = applyMapper.selectApplyPage(
                new Page<>(1, 5), new ApplyQueryDTO(), scope, null);
        vo.setRecent(recent.getRecords());
        return vo;
    }
}
