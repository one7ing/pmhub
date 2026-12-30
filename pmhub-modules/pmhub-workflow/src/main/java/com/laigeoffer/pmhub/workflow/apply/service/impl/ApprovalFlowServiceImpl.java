package com.laigeoffer.pmhub.workflow.apply.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.laigeoffer.pmhub.api.system.UserFeignService;
import com.laigeoffer.pmhub.api.system.domain.dto.SysUserDTO;
import com.laigeoffer.pmhub.base.core.constant.RoleKeys;
import com.laigeoffer.pmhub.base.core.constant.SecurityConstants;
import com.laigeoffer.pmhub.base.core.core.domain.R;
import com.laigeoffer.pmhub.base.core.core.domain.entity.SysRole;
import com.laigeoffer.pmhub.base.core.core.domain.model.LoginUser;
import com.laigeoffer.pmhub.base.core.core.domain.vo.SysUserVO;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import com.laigeoffer.pmhub.base.security.utils.SecurityUtils;
import com.laigeoffer.pmhub.workflow.apply.domain.ApprovalFlow;
import com.laigeoffer.pmhub.workflow.apply.domain.ApprovalFlowNode;
import com.laigeoffer.pmhub.workflow.apply.domain.ProjectApply;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.ApprovalTypeSaveDTO;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.FlowNodeSaveDTO;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.FlowSaveDTO;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.FormFieldDTO;
import com.laigeoffer.pmhub.workflow.apply.domain.vo.ApprovalFlowVO;
import com.laigeoffer.pmhub.workflow.apply.domain.vo.ApprovalTypeBriefVO;
import com.laigeoffer.pmhub.workflow.apply.domain.vo.ApprovalTypeVO;
import com.laigeoffer.pmhub.workflow.apply.domain.vo.ApprovalUserOptionVO;
import com.laigeoffer.pmhub.workflow.apply.domain.vo.FlowApproverVO;
import com.laigeoffer.pmhub.workflow.apply.domain.vo.FlowNodeConfigVO;
import com.laigeoffer.pmhub.workflow.apply.enums.ApplyStatusEnum;
import com.laigeoffer.pmhub.workflow.apply.enums.ApproverTypeEnum;
import com.laigeoffer.pmhub.workflow.apply.enums.MultiModeEnum;
import com.laigeoffer.pmhub.workflow.apply.enums.PostActionEnum;
import com.laigeoffer.pmhub.workflow.apply.mapper.ApprovalFlowMapper;
import com.laigeoffer.pmhub.workflow.apply.mapper.ApprovalFlowNodeMapper;
import com.laigeoffer.pmhub.workflow.apply.mapper.ProjectApplyMapper;
import com.laigeoffer.pmhub.workflow.apply.service.IApprovalFlowService;
import com.laigeoffer.pmhub.workflow.apply.support.FormSchemaCodec;
import com.laigeoffer.pmhub.workflow.apply.support.FormSchemaValidator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * 审批类型与流程配置实现。
 * <p>
 * 审批类型和流程合并在一张 pmhub_approval_flow 表里：flow_key 既是业务入口，
 * 也是发起申报时给用户选择的类型编码；表单 schema 与终审动作挂在同一条记录上。
 *
 * @author pmhub
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ApprovalFlowServiceImpl implements IApprovalFlowService {

    /** 节点编码只允许大写字母、数字、下划线，长度和字段 varchar(24) 对齐 */
    private static final Pattern NODE_CODE_PATTERN = Pattern.compile("^[A-Z][A-Z0-9_]{0,23}$");

    /** 类型编码只允许大写字母、数字、下划线，长度和字段 varchar(32) 对齐 */
    private static final Pattern TYPE_CODE_PATTERN = Pattern.compile("^[A-Z][A-Z0-9_]{0,31}$");

    /** 角色标识只允许字母、数字、下划线，防止脏数据写入审批配置 */
    private static final Pattern ROLE_KEY_PATTERN = Pattern.compile("^[A-Za-z][A-Za-z0-9_]{0,63}$");

    private static final int MAX_TYPE_NAME_LENGTH = 64;

    private static final int MAX_REMARK_LENGTH = 500;

    private static final int MAX_NODE_NAME_LENGTH = 32;

    private static final int MAX_NODE_REMARK_LENGTH = 200;

    private static final int MAX_NODE_APPROVERS = 50;

    private static final int NODE_ENABLED = 0;

    private static final int NODE_DISABLED = 1;

    private static final int ENABLED_STATUS = 0;

    private static final int DISABLED_STATUS = 1;

    private final ApprovalFlowMapper flowMapper;
    private final ApprovalFlowNodeMapper nodeMapper;
    private final ProjectApplyMapper applyMapper;
    private final FormSchemaCodec codec;
    private final FormSchemaValidator schemaValidator;
    private final UserFeignService userFeignService;

    /**
     * 系统用户目录快照，单次保存/读取只拉一次用户服务，避免逐节点重复远程调用。
     */
    private static class UserDirectory {
        private final List<SysUserVO> users = new ArrayList<>();
        private final Map<Long, SysUserVO> usersById = new HashMap<>();
        private final Map<String, String> roleNames = new HashMap<>();
        private final Map<String, Integer> roleUserCounts = new HashMap<>();
    }

    // ==================================================================
    // 类型管理
    // ==================================================================

    @Override
    public List<ApprovalTypeVO> listTypes(String keyword, Integer status) {
        // 状态筛选只接受启用/停用两个值，避免传入脏值导致查询结果不明
        validateStatusFilter(status);
        LambdaQueryWrapper<ApprovalFlow> wrapper = new LambdaQueryWrapper<>();
        if (status != null) {
            wrapper.eq(ApprovalFlow::getStatus, status);
        }
        String kw = StringUtils.trim(keyword);
        if (StringUtils.isNotBlank(kw)) {
            // 关键字同时匹配类型名称和类型编码
            wrapper.and(w -> w.like(ApprovalFlow::getFlowName, kw).or().like(ApprovalFlow::getFlowKey, kw));
        }
        wrapper.orderByDesc(ApprovalFlow::getBuiltIn).orderByAsc(ApprovalFlow::getId);
        List<ApprovalFlow> flows = flowMapper.selectList(wrapper);
        List<ApprovalTypeVO> result = new ArrayList<>();
        if (flows == null) {
            return result;
        }
        // 单次逐条组装统计，类型数量很少，保持逻辑简单
        for (ApprovalFlow flow : flows) {
            result.add(toTypeVO(flow, false));
        }
        return result;
    }

    @Override
    public List<ApprovalTypeBriefVO> listEnabledTypes() {
        List<ApprovalFlow> flows = flowMapper.selectList(new LambdaQueryWrapper<ApprovalFlow>()
                .eq(ApprovalFlow::getStatus, ENABLED_STATUS)
                .orderByDesc(ApprovalFlow::getBuiltIn)
                .orderByAsc(ApprovalFlow::getId));
        List<ApprovalTypeBriefVO> result = new ArrayList<>();
        if (flows == null) {
            return result;
        }
        for (ApprovalFlow flow : flows) {
            ApprovalTypeBriefVO vo = new ApprovalTypeBriefVO();
            vo.setFlowKey(flow.getFlowKey());
            vo.setFlowName(flow.getFlowName());
            vo.setFormSchema(codec.readSchema(flow.getFormSchema()));
            vo.setBuiltIn(flow.getBuiltIn());
            vo.setPostAction(flow.getPostAction());
            result.add(vo);
        }
        return result;
    }

    @Override
    public ApprovalTypeVO getType(String flowKey) {
        ApprovalFlow flow = requireFlow(flowKey);
        return toTypeVO(flow, true);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveType(ApprovalTypeSaveDTO dto) {
        // 写操作仅管理员可用
        LoginUser me = requireAdmin();
        if (dto == null) {
            throw new ServiceException("审批类型参数不能为空");
        }
        // id 为空走新建，有值走编辑
        if (dto.getId() == null) {
            createType(dto, me);
            return;
        }
        updateType(dto, me);
    }

    /**
     * 新建审批类型。
     *
     * @param dto 保存入参
     * @param me  当前管理员
     */
    private void createType(ApprovalTypeSaveDTO dto, LoginUser me) {
        String flowKey = StringUtils.trim(dto.getFlowKey());
        if (StringUtils.isBlank(flowKey)) {
            throw new ServiceException("类型编码不能为空");
        }
        // 类型编码是创建后不可修改的稳定标识，格式必须受限
        if (!TYPE_CODE_PATTERN.matcher(flowKey).matches()) {
            throw new ServiceException("类型编码只能用大写字母、数字和下划线，以字母开头且不超过 32 位");
        }
        String flowName = requireFlowName(dto.getFlowName());
        String remark = validateRemark(dto.getRemark());
        Integer status = dto.getStatus() == null ? ENABLED_STATUS : dto.getStatus();
        validateStatusValue(status);
        // 编码必须全局唯一
        Long exists = flowMapper.selectCount(new LambdaQueryWrapper<ApprovalFlow>()
                .eq(ApprovalFlow::getFlowKey, flowKey));
        if (exists != null && exists > 0) {
            throw new ServiceException("类型编码已存在：" + flowKey);
        }
        // 先校验表单，再校验终审动作与表单字段的关联
        List<FormFieldDTO> schema = schemaValidator.validateAndNormalize(dto.getFormSchema());
        String action = StringUtils.isBlank(dto.getPostAction())
                ? PostActionEnum.NONE.getCode() : dto.getPostAction().trim();
        Map<String, Object> config = schemaValidator.validatePostAction(flowKey, action, dto.getPostConfig(), schema);

        Date now = new Date();
        ApprovalFlow flow = new ApprovalFlow();
        flow.setFlowKey(flowKey);
        flow.setFlowName(flowName);
        flow.setStatus(status);
        flow.setRemark(remark);
        flow.setFormSchema(codec.writeSchema(schema));
        flow.setPostAction(action);
        flow.setPostConfig(codec.writeConfig(config));
        flow.setBuiltIn(0);
        flow.setCreatedBy(operatorName(me));
        flow.setCreatedTime(now);
        flow.setUpdatedBy(operatorName(me));
        flow.setUpdatedTime(now);
        flowMapper.insert(flow);
        log.info("[审批类型] {} 新建类型 {}（{}），字段 {} 个", operatorName(me), flowKey, flowName, schema.size());
    }

    /**
     * 编辑审批类型。
     *
     * @param dto 保存入参
     * @param me  当前管理员
     */
    private void updateType(ApprovalTypeSaveDTO dto, LoginUser me) {
        ApprovalFlow existing = flowMapper.selectById(dto.getId());
        if (existing == null) {
            throw new ServiceException("审批类型不存在，可能已被删除");
        }
        // 类型编码创建后不可修改，允许前端传空或原值
        String submittedKey = StringUtils.trim(dto.getFlowKey());
        if (StringUtils.isNotBlank(submittedKey) && !submittedKey.equals(existing.getFlowKey())) {
            throw new ServiceException("类型编码创建后不可修改");
        }
        String flowName = requireFlowName(dto.getFlowName());
        String remark = validateRemark(dto.getRemark());
        Integer status = dto.getStatus() == null ? existing.getStatus() : dto.getStatus();
        validateStatusValue(status);

        boolean builtIn = existing.getBuiltIn() != null && existing.getBuiltIn() == 1;
        String formSchemaJson;
        String postAction;
        String postConfigJson;
        // 内置类型只能改名称/状态/备注，表单和终审动作由系统维护
        if (builtIn) {
            ensureBuiltInUnchanged(dto, existing);
            formSchemaJson = existing.getFormSchema();
            postAction = existing.getPostAction();
            postConfigJson = existing.getPostConfig();
        } else {
            List<FormFieldDTO> schema = schemaValidator.validateAndNormalize(dto.getFormSchema());
            String action = StringUtils.isBlank(dto.getPostAction())
                    ? PostActionEnum.NONE.getCode() : dto.getPostAction().trim();
            Map<String, Object> config = schemaValidator.validatePostAction(
                    existing.getFlowKey(), action, dto.getPostConfig(), schema);
            formSchemaJson = codec.writeSchema(schema);
            postAction = action;
            postConfigJson = codec.writeConfig(config);
        }

        existing.setFlowName(flowName);
        existing.setStatus(status);
        existing.setRemark(remark);
        existing.setFormSchema(formSchemaJson);
        existing.setPostAction(postAction);
        existing.setPostConfig(postConfigJson);
        existing.setUpdatedBy(operatorName(me));
        existing.setUpdatedTime(new Date());
        flowMapper.updateById(existing);
        log.info("[审批类型] {} 更新类型 {}", operatorName(me), existing.getFlowKey());
    }

    /**
     * 校验内置类型的表单和终审动作未被修改。
     *
     * @param dto      提交入参
     * @param existing 数据库现有配置
     */
    private void ensureBuiltInUnchanged(ApprovalTypeSaveDTO dto, ApprovalFlow existing) {
        // 表单结构传了就必须与库里完全一致
        if (dto.getFormSchema() != null) {
            List<FormFieldDTO> stored = codec.readSchema(existing.getFormSchema());
            if (!Objects.equals(stored, dto.getFormSchema())) {
                throw new ServiceException("内置审批类型的表单由系统维护，不允许修改");
            }
        }
        // 传了终审动作则必须与库里一致
        if (StringUtils.isNotBlank(dto.getPostAction())
                && !dto.getPostAction().trim().equals(existing.getPostAction())) {
            throw new ServiceException("内置审批类型的终审动作由系统维护，不允许修改");
        }
        // 传了动作参数则必须与库里一致
        if (dto.getPostConfig() != null) {
            Map<String, Object> stored = codec.readConfig(existing.getPostConfig());
            if (!Objects.equals(stored, dto.getPostConfig())) {
                throw new ServiceException("内置审批类型的终审动作参数由系统维护，不允许修改");
            }
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void changeTypeStatus(Long id, Integer status) {
        // 写操作仅管理员可用
        LoginUser me = requireAdmin();
        if (id == null) {
            throw new ServiceException("审批类型 id 不能为空");
        }
        validateStatusValue(status);
        ApprovalFlow flow = flowMapper.selectById(id);
        if (flow == null) {
            throw new ServiceException("审批类型不存在，可能已被删除");
        }
        flow.setStatus(status);
        flow.setUpdatedBy(operatorName(me));
        flow.setUpdatedTime(new Date());
        flowMapper.updateById(flow);
        log.info("[审批类型] {} 将类型 {} 状态改为 {}", operatorName(me), flow.getFlowKey(), status);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteType(Long id) {
        // 写操作仅管理员可用
        LoginUser me = requireAdmin();
        if (id == null) {
            throw new ServiceException("审批类型 id 不能为空");
        }
        ApprovalFlow flow = flowMapper.selectById(id);
        if (flow == null) {
            throw new ServiceException("审批类型不存在，可能已被删除");
        }
        // 内置类型不允许删除
        if (flow.getBuiltIn() != null && flow.getBuiltIn() == 1) {
            throw new ServiceException("内置审批类型不允许删除");
        }
        // 已有申报单关联时不允许删除，只能停用
        Long applyCount = applyMapper.selectCount(new LambdaQueryWrapper<ProjectApply>()
                .eq(ProjectApply::getTypeCode, flow.getFlowKey()));
        if (applyCount != null && applyCount > 0) {
            throw new ServiceException("该审批类型下已有申报单，不能删除，可改为停用");
        }
        // 节点模板随类型一并清理
        nodeMapper.delete(new LambdaQueryWrapper<ApprovalFlowNode>()
                .eq(ApprovalFlowNode::getFlowId, flow.getId()));
        flowMapper.deleteById(flow.getId());
        log.info("[审批类型] {} 删除类型 {}", operatorName(me), flow.getFlowKey());
    }

    // ==================================================================
    // 读
    // ==================================================================

    @Override
    public ApprovalFlowVO get(String flowKey) {
        ApprovalFlow flow = requireFlow(flowKey);
        ApprovalFlowVO vo = new ApprovalFlowVO();
        vo.setId(flow.getId());
        vo.setFlowKey(flow.getFlowKey());
        vo.setFlowName(flow.getFlowName());
        vo.setStatus(flow.getStatus());
        vo.setRemark(flow.getRemark());
        vo.setFormSchema(codec.readSchema(flow.getFormSchema()));
        vo.setPostAction(flow.getPostAction());
        vo.setPostConfig(codec.readConfig(flow.getPostConfig()));
        vo.setBuiltIn(flow.getBuiltIn());
        vo.setUpdatedTime(flow.getUpdatedTime());
        vo.setNodes(buildNodeConfigVOs(flow.getId()));
        // 待办数按当前类型统计，避免不同类型互相串数
        vo.setPendingCount(applyMapper.selectCount(new LambdaQueryWrapper<ProjectApply>()
                .eq(ProjectApply::getTypeCode, flow.getFlowKey())
                .eq(ProjectApply::getStatus, ApplyStatusEnum.PENDING.getCode())));
        return vo;
    }

    @Override
    public List<ApprovalFlowNode> activeNodes(String flowKey) {
        String key = StringUtils.isBlank(flowKey) ? FLOW_PROJECT_APPLY : flowKey;
        ApprovalFlow flow = requireFlow(key);
        if (flow.getStatus() != null && flow.getStatus() != 0) {
            throw new ServiceException("审批流【" + flow.getFlowName() + "】已停用，暂时无法提交，请联系管理员");
        }
        List<ApprovalFlowNode> all = listNodes(flow.getId());
        List<ApprovalFlowNode> active = new ArrayList<>(all.size());
        for (ApprovalFlowNode node : all) {
            if (node.enabledNow()) {
                active.add(node);
            }
        }
        if (active.isEmpty()) {
            throw new ServiceException("审批流没有启用的节点，请联系管理员配置");
        }
        return active;
    }

    @Override
    public Map<String, ApprovalFlowNode> nodeMap(String flowKey) {
        // 这里对"配置不存在"是容忍的：列表页要给历史单据显示节点名，
        // 不能因为流程定义被误删就整页 500，最多是节点名显示不出来
        ApprovalFlow flow = findFlow(StringUtils.isBlank(flowKey) ? FLOW_PROJECT_APPLY : flowKey);
        if (flow == null) {
            return new HashMap<>();
        }
        List<ApprovalFlowNode> all = listNodes(flow.getId());
        Map<String, ApprovalFlowNode> map = new HashMap<>(all.size() * 2);
        for (ApprovalFlowNode node : all) {
            map.put(node.getNodeCode(), node);
        }
        return map;
    }

    @Override
    public ApprovalFlowNode requireNode(String nodeCode, String flowKey) {
        if (StringUtils.isBlank(nodeCode)) {
            throw new ServiceException("审批节点不能为空");
        }
        ApprovalFlowNode node = nodeMap(flowKey).get(nodeCode);
        if (node == null) {
            throw new ServiceException("审批节点【" + nodeCode + "】不存在，可能已被删除，请刷新页面");
        }
        return node;
    }

    private List<ApprovalFlowNode> listNodes(Long flowId) {
        List<ApprovalFlowNode> nodes = nodeMapper.selectList(new LambdaQueryWrapper<ApprovalFlowNode>()
                .eq(ApprovalFlowNode::getFlowId, flowId)
                .orderByAsc(ApprovalFlowNode::getSeq));
        return nodes == null ? Collections.emptyList() : nodes;
    }

    private ApprovalFlow requireFlow(String flowKey) {
        String key = StringUtils.isBlank(flowKey) ? FLOW_PROJECT_APPLY : flowKey.trim();
        ApprovalFlow flow = findFlow(key);
        if (flow == null) {
            throw new ServiceException("审批类型【" + key + "】不存在，请先确认类型是否已配置");
        }
        return flow;
    }

    private ApprovalFlow findFlow(String flowKey) {
        return flowMapper.selectOne(new LambdaQueryWrapper<ApprovalFlow>()
                .eq(ApprovalFlow::getFlowKey, flowKey)
                .last("limit 1"));
    }

    /**
     * 组装类型视图。
     *
     * @param flow        流程实体
     * @param includeNodes 是否带节点列表
     * @return 类型视图
     */
    private ApprovalTypeVO toTypeVO(ApprovalFlow flow, boolean includeNodes) {
        ApprovalTypeVO vo = new ApprovalTypeVO();
        vo.setId(flow.getId());
        vo.setFlowKey(flow.getFlowKey());
        vo.setFlowName(flow.getFlowName());
        vo.setStatus(flow.getStatus());
        vo.setRemark(flow.getRemark());
        vo.setFormSchema(codec.readSchema(flow.getFormSchema()));
        vo.setPostAction(flow.getPostAction());
        vo.setPostConfig(codec.readConfig(flow.getPostConfig()));
        vo.setBuiltIn(flow.getBuiltIn());
        vo.setUpdatedTime(flow.getUpdatedTime());
        // 列表查询不加载节点，配置详情才加载
        if (includeNodes) {
            vo.setNodes(listNodes(flow.getId()));
        }
        // 统计当前类型审批中与非删除申报单总数
        vo.setPendingCount(applyMapper.selectCount(new LambdaQueryWrapper<ProjectApply>()
                .eq(ProjectApply::getTypeCode, flow.getFlowKey())
                .eq(ProjectApply::getStatus, ApplyStatusEnum.PENDING.getCode())));
        vo.setApplyCount(applyMapper.selectCount(new LambdaQueryWrapper<ProjectApply>()
                .eq(ProjectApply::getTypeCode, flow.getFlowKey())));
        return vo;
    }

    // ==================================================================
    // 节点配置读写
    // ==================================================================

    @Override
    public List<ApprovalUserOptionVO> userOptions(String keyword) {
        // 人员下拉只展示系统里状态正常的用户，远程失败直接提示而不是返回空列表误导管理员
        UserDirectory directory = loadUserDirectory(true);
        String kw = StringUtils.trim(keyword);
        String lowerKw = kw == null ? null : kw.toLowerCase(Locale.ROOT);
        List<ApprovalUserOptionVO> result = new ArrayList<>();
        for (SysUserVO user : directory.users) {
            String deptName = user.getDept() == null ? null : user.getDept().getDeptName();
            // 关键字为空时返回全部，否则匹配姓名、账号、部门任意一项
            if (StringUtils.isNotBlank(lowerKw)
                    && !containsIgnoreCase(user.getNickName(), lowerKw)
                    && !containsIgnoreCase(user.getUserName(), lowerKw)
                    && !containsIgnoreCase(deptName, lowerKw)) {
                continue;
            }
            ApprovalUserOptionVO vo = new ApprovalUserOptionVO();
            vo.setUserId(user.getUserId());
            vo.setUserName(user.getUserName());
            vo.setNickName(StringUtils.isBlank(user.getNickName()) ? user.getUserName() : user.getNickName());
            vo.setDeptId(user.getDeptId());
            vo.setDeptName(deptName);
            List<String> roleKeys = new ArrayList<>();
            if (user.getRoles() != null) {
                for (SysRole role : user.getRoles()) {
                    if (role != null && StringUtils.isNotBlank(role.getRoleKey())) {
                        roleKeys.add(role.getRoleKey().trim());
                    }
                }
            }
            Collections.sort(roleKeys);
            vo.setRoleKeys(roleKeys);
            result.add(vo);
        }
        // 下拉顺序固定按 userId 升序，避免每次刷新顺序漂移
        result.sort(Comparator.comparing(ApprovalUserOptionVO::getUserId));
        return result;
    }

    @Override
    public List<com.laigeoffer.pmhub.workflow.apply.domain.vo.ApprovalDeptOptionVO> deptOptions() {
        // 复用审批人员目录数据源，从启用用户所属部门汇总真实部门，不依赖部门管理权限
        UserDirectory directory = loadUserDirectory(true);
        Map<Long, String> deptMap = new TreeMap<>();
        for (SysUserVO user : directory.users) {
            // 部门 id 与名称都完整才进入下拉，缺一不可
            if (user.getDeptId() != null && StringUtils.isNotBlank(user.getDept() == null ? null : user.getDept().getDeptName())) {
                deptMap.putIfAbsent(user.getDeptId(), user.getDept().getDeptName().trim());
            }
        }
        List<com.laigeoffer.pmhub.workflow.apply.domain.vo.ApprovalDeptOptionVO> result = new ArrayList<>();
        for (Map.Entry<Long, String> entry : deptMap.entrySet()) {
            com.laigeoffer.pmhub.workflow.apply.domain.vo.ApprovalDeptOptionVO vo = new com.laigeoffer.pmhub.workflow.apply.domain.vo.ApprovalDeptOptionVO();
            vo.setDeptId(entry.getKey());
            vo.setDeptName(entry.getValue());
            result.add(vo);
        }
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveNodes(FlowSaveDTO dto) {
        // 写操作仅管理员可用
        LoginUser me = requireAdmin();
        if (dto == null) {
            throw new ServiceException("流程配置不能为空");
        }
        String flowKey = StringUtils.trim(dto.getFlowKey());
        if (StringUtils.isBlank(flowKey)) {
            throw new ServiceException("审批类型编码不能为空");
        }
        ApprovalFlow flow = requireFlow(flowKey);
        // 先完成全部节点校验（含远程用户校验），任何失败都不会进入删除/插入阶段
        List<ApprovalFlowNode> nodes = validateNodes(dto.getNodes());

        flow.setUpdatedBy(operatorName(me));
        flow.setUpdatedTime(new Date());
        flowMapper.updateById(flow);

        // 全量重写：先清后插，seq 由后端按数组顺序重排，已提交单据走快照不受影响
        nodeMapper.delete(new LambdaQueryWrapper<ApprovalFlowNode>()
                .eq(ApprovalFlowNode::getFlowId, flow.getId()));
        int seq = 1;
        for (ApprovalFlowNode node : nodes) {
            node.setId(null);
            node.setFlowId(flow.getId());
            node.setSeq(seq++);
            nodeMapper.insert(node);
        }
        log.info("[审批流] {} 更新 {} 的节点配置，共 {} 级", operatorName(me), flow.getFlowKey(), nodes.size());
    }

    /**
     * 校验并清洗节点配置入参。
     *
     * @param nodes 前端提交的节点列表，顺序即审批顺序
     * @return 清洗后的节点实体，seq 与 flowId 由保存阶段填充
     */
    private List<ApprovalFlowNode> validateNodes(List<FlowNodeSaveDTO> nodes) {
        if (nodes == null || nodes.isEmpty()) {
            throw new ServiceException("至少要保留一个审批节点");
        }
        // 用户存在性与状态一次性校验，用户服务不可用时直接抛错阻断落库
        UserDirectory directory = loadUserDirectory(true);
        Set<String> codes = new HashSet<>();
        boolean hasEnabled = false;
        List<ApprovalFlowNode> cleaned = new ArrayList<>(nodes.size());
        for (int i = 0; i < nodes.size(); i++) {
            FlowNodeSaveDTO node = nodes.get(i);
            int position = i + 1;
            if (node == null) {
                throw new ServiceException("第 " + position + " 个审批节点不能为空");
            }
            String code = StringUtils.trim(node.getNodeCode());
            if (StringUtils.isBlank(code)) {
                throw new ServiceException("第 " + position + " 级的节点编码不能为空");
            }
            if (!NODE_CODE_PATTERN.matcher(code).matches()) {
                throw new ServiceException("第 " + position + " 级的节点编码只能用大写字母、数字和下划线，且以字母开头：" + code);
            }
            if (!codes.add(code)) {
                throw new ServiceException("节点编码重复：" + code);
            }
            String nodeName = StringUtils.trim(node.getNodeName());
            if (StringUtils.isBlank(nodeName)) {
                throw new ServiceException("第 " + position + " 级的节点名称不能为空");
            }
            if (nodeName.length() > MAX_NODE_NAME_LENGTH) {
                throw new ServiceException("第 " + position + " 级的节点名称不能超过 " + MAX_NODE_NAME_LENGTH + " 个字");
            }
            ApproverTypeEnum approverType = ApproverTypeEnum.fromCode(node.getApproverType());
            if (approverType == null) {
                throw new ServiceException("第 " + position + " 级审批来源不合法");
            }
            Integer rawMultiMode = node.getMultiMode();
            if (rawMultiMode != null && MultiModeEnum.fromCode(rawMultiMode) == null) {
                throw new ServiceException("第 " + position + " 级多人审批模式不合法");
            }
            Integer enabled = node.getEnabled() == null ? NODE_ENABLED : node.getEnabled();
            if (enabled != NODE_ENABLED && enabled != NODE_DISABLED) {
                throw new ServiceException("第 " + position + " 级启用状态不合法");
            }
            String remark = StringUtils.trim(node.getRemark());
            if (remark != null && remark.length() > MAX_NODE_REMARK_LENGTH) {
                throw new ServiceException("第 " + position + " 级节点备注不能超过 " + MAX_NODE_REMARK_LENGTH + " 个字");
            }

            ApprovalFlowNode item = new ApprovalFlowNode();
            item.setNodeCode(code);
            item.setNodeName(nodeName);
            item.setApproverType(approverType.getCode());
            item.setEnabled(enabled);
            item.setRemark(remark);
            if (approverType == ApproverTypeEnum.SPECIFIED) {
                List<Long> approverIds = normalizeApproverIds(node.getApproverIds(), position, directory);
                if (approverIds.isEmpty()) {
                    throw new ServiceException("第 " + position + " 级必须选择指定人员");
                }
                // 指定多人时必须明确会签/或签/依次，单人统一存会签占位
                int multiMode = MultiModeEnum.COUNTERSIGN.getCode();
                if (approverIds.size() > 1) {
                    if (rawMultiMode == null) {
                        throw new ServiceException("第 " + position + " 级有多个审批人，请选择会签、或签或依次审批");
                    }
                    multiMode = rawMultiMode;
                }
                item.setRoleKey(null);
                item.setApproverIds(joinApproverIds(approverIds));
                item.setMultiMode(multiMode);
            } else {
                String roleKey = StringUtils.trim(node.getRoleKey());
                if (StringUtils.isBlank(roleKey)) {
                    throw new ServiceException("第 " + position + " 级必须选择审批角色");
                }
                if (!ROLE_KEY_PATTERN.matcher(roleKey).matches()) {
                    throw new ServiceException("第 " + position + " 级审批角色标识不合法：" + roleKey);
                }
                // 按角色未传多人模式时默认会签；当前角色无用户也允许保存，由前端提示 0 人
                int multiMode = rawMultiMode == null ? MultiModeEnum.COUNTERSIGN.getCode() : rawMultiMode;
                item.setRoleKey(roleKey);
                item.setApproverIds(null);
                item.setMultiMode(multiMode);
            }
            if (item.enabledNow()) {
                hasEnabled = true;
            }
            cleaned.add(item);
        }
        if (!hasEnabled) {
            throw new ServiceException("至少要有一个启用的节点，否则新提交的单子没有地方可去");
        }
        return cleaned;
    }

    /**
     * 清洗并校验指定人员 ID 列表。
     *
     * @param ids      前端传入的用户 ID 列表
     * @param position 节点序号，用于错误提示
     * @param directory 系统用户目录
     * @return 去重并按 userId 升序排列的列表
     */
    private List<Long> normalizeApproverIds(List<Long> ids, int position, UserDirectory directory) {
        TreeSet<Long> sorted = new TreeSet<>();
        if (ids != null) {
            for (Long id : ids) {
                if (id == null || id <= 0) {
                    throw new ServiceException("第 " + position + " 级指定人员不合法");
                }
                sorted.add(id);
            }
        }
        if (sorted.size() > MAX_NODE_APPROVERS) {
            throw new ServiceException("第 " + position + " 级最多指定 " + MAX_NODE_APPROVERS + " 个审批人");
        }
        for (Long id : sorted) {
            if (!directory.usersById.containsKey(id)) {
                throw new ServiceException("第 " + position + " 级指定人员不存在：" + id);
            }
        }
        return new ArrayList<>(sorted);
    }

    /**
     * 将用户 ID 列表拼成数据库存储的逗号分隔字符串。
     *
     * @param ids 已排序的用户 ID
     * @return 逗号分隔字符串
     */
    private String joinApproverIds(List<Long> ids) {
        StringBuilder builder = new StringBuilder();
        for (Long id : ids) {
            if (builder.length() > 0) {
                builder.append(',');
            }
            builder.append(id);
        }
        return builder.toString();
    }

    /**
     * 读取并组装节点配置视图。
     *
     * @param flowId 流程主键
     * @return 节点配置视图列表
     */
    private List<FlowNodeConfigVO> buildNodeConfigVOs(Long flowId) {
        List<ApprovalFlowNode> nodes = listNodes(flowId);
        if (nodes.isEmpty()) {
            return Collections.emptyList();
        }
        // 配置读取对用户服务降级容忍，服务不可用时仍能展示节点与原始 ID
        UserDirectory directory = loadUserDirectory(false);
        List<FlowNodeConfigVO> result = new ArrayList<>(nodes.size());
        for (ApprovalFlowNode node : nodes) {
            FlowNodeConfigVO vo = new FlowNodeConfigVO();
            vo.setId(node.getId());
            vo.setSeq(node.getSeq());
            vo.setNodeCode(node.getNodeCode());
            vo.setNodeName(node.getNodeName());
            int approverType = node.getApproverType() == null
                    ? ApproverTypeEnum.ROLE.getCode() : node.getApproverType();
            vo.setApproverType(approverType);
            vo.setRoleKey(node.getRoleKey());
            vo.setMultiMode(node.getMultiMode() == null
                    ? MultiModeEnum.COUNTERSIGN.getCode() : node.getMultiMode());
            vo.setEnabled(node.getEnabled() == null ? NODE_ENABLED : node.getEnabled());
            vo.setRemark(node.getRemark());
            if (approverType == ApproverTypeEnum.ROLE.getCode()) {
                String roleKey = node.getRoleKey();
                vo.setRoleName(directory.roleNames.getOrDefault(roleKey, roleKey));
                vo.setRoleUserCount(directory.roleUserCounts.getOrDefault(roleKey, 0));
            } else {
                List<Long> ids = parseApproverIds(node.getApproverIds());
                vo.setApproverIds(ids);
                List<FlowApproverVO> approvers = new ArrayList<>(ids.size());
                for (Long id : ids) {
                    SysUserVO user = directory.usersById.get(id);
                    FlowApproverVO approver = new FlowApproverVO();
                    approver.setUserId(id);
                    if (user == null) {
                        approver.setNickName("用户#" + id);
                    } else {
                        approver.setUserName(user.getUserName());
                        approver.setNickName(StringUtils.isBlank(user.getNickName())
                                ? user.getUserName() : user.getNickName());
                        if (user.getDept() != null) {
                            approver.setDeptName(user.getDept().getDeptName());
                        }
                    }
                    approvers.add(approver);
                }
                vo.setApprovers(approvers);
            }
            result.add(vo);
        }
        return result;
    }

    /**
     * 解析数据库存储的逗号分隔审批人 ID。
     *
     * @param raw 逗号分隔字符串
     * @return 去重升序的用户 ID 列表
     */
    private List<Long> parseApproverIds(String raw) {
        if (StringUtils.isBlank(raw)) {
            return Collections.emptyList();
        }
        TreeSet<Long> sorted = new TreeSet<>();
        for (String part : raw.split(",")) {
            String value = part.trim();
            if (value.isEmpty()) {
                continue;
            }
            try {
                sorted.add(Long.parseLong(value));
            } catch (NumberFormatException e) {
                log.warn("[审批流] 忽略非法审批人 ID：{}", value);
            }
        }
        return new ArrayList<>(sorted);
    }

    /**
     * 从系统用户服务加载启用用户与角色信息。
     *
     * @param strict true 表示远程失败或返回异常时抛业务异常，false 表示降级返回空目录
     * @return 用户目录
     */
    private UserDirectory loadUserDirectory(boolean strict) {
        UserDirectory directory = new UserDirectory();
        R<List<SysUserVO>> response;
        try {
            SysUserDTO query = new SysUserDTO();
            query.setStatus("0");
            response = userFeignService.listOfInner(query, SecurityConstants.INNER);
        } catch (Exception e) {
            log.warn("[审批流] 调用系统用户服务失败", e);
            if (strict) {
                throw new ServiceException("获取系统用户失败：用户服务暂时不可用，请稍后重试");
            }
            return directory;
        }
        if (response == null || response.getCode() != R.SUCCESS || response.getData() == null) {
            if (strict) {
                throw new ServiceException("获取系统用户失败：用户服务暂时不可用，请稍后重试");
            }
            return directory;
        }
        for (SysUserVO user : response.getData()) {
            if (user == null || user.getUserId() == null || "1".equals(user.getStatus())) {
                continue;
            }
            directory.users.add(user);
            directory.usersById.put(user.getUserId(), user);
            if (user.getRoles() == null) {
                continue;
            }
            for (SysRole role : user.getRoles()) {
                if (role == null || StringUtils.isBlank(role.getRoleKey())) {
                    continue;
                }
                String roleKey = role.getRoleKey().trim();
                String roleName = StringUtils.isBlank(role.getRoleName()) ? roleKey : role.getRoleName();
                directory.roleNames.putIfAbsent(roleKey, roleName);
                directory.roleUserCounts.merge(roleKey, 1, Integer::sum);
            }
        }
        return directory;
    }

    private boolean containsIgnoreCase(String text, String lowerKeyword) {
        return text != null && text.toLowerCase(Locale.ROOT).contains(lowerKeyword);
    }

    // ==================================================================
    // 权限与通用校验
    // ==================================================================

    /**
     * 校验当前登录人为管理员并返回登录用户。
     * <p>
     * 拆成 protected 方法便于单元测试覆盖业务逻辑，不需要启动完整安全上下文。
     *
     * @return 当前管理员
     */
    protected LoginUser requireAdmin() {
        LoginUser me = SecurityUtils.getLoginUser();
        if (me == null || me.getUserId() == null) {
            throw new ServiceException("登录已失效，请重新登录");
        }
        Set<String> roles = me.getRoles() == null ? new HashSet<>() : me.getRoles();
        // 审批类型影响所有申报入口，只允许超级管理员修改
        if (!SecurityUtils.isAdmin(me.getUserId()) && !roles.contains(RoleKeys.ADMIN)) {
            throw new ServiceException("只有管理员可以修改审批流");
        }
        return me;
    }

    private String operatorName(LoginUser me) {
        return StringUtils.isBlank(me.getUsername()) ? String.valueOf(me.getUserId()) : me.getUsername();
    }

    private String requireFlowName(String flowName) {
        String name = StringUtils.trim(flowName);
        if (StringUtils.isBlank(name)) {
            throw new ServiceException("类型名称不能为空");
        }
        if (name.length() > MAX_TYPE_NAME_LENGTH) {
            throw new ServiceException("类型名称不能超过 " + MAX_TYPE_NAME_LENGTH + " 个字");
        }
        return name;
    }

    private String validateRemark(String remark) {
        String value = StringUtils.trim(remark);
        if (value != null && value.length() > MAX_REMARK_LENGTH) {
            throw new ServiceException("备注不能超过 " + MAX_REMARK_LENGTH + " 个字");
        }
        return value;
    }

    private void validateStatusFilter(Integer status) {
        // 列表筛选允许为空，传值只允许 0/1
        if (status != null && status != ENABLED_STATUS && status != DISABLED_STATUS) {
            throw new ServiceException("审批类型状态只能是 0 启用或 1 停用");
        }
    }

    private void validateStatusValue(Integer status) {
        if (status == null) {
            throw new ServiceException("审批类型状态不能为空");
        }
        validateStatusFilter(status);
    }
}