package com.laigeoffer.pmhub.project.service.impl;

import com.alibaba.fastjson2.JSON;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInfo;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.project.domain.TcCase;
import com.laigeoffer.pmhub.project.domain.TcCaseProperty;
import com.laigeoffer.pmhub.project.domain.TcCasePropertyValue;
import com.laigeoffer.pmhub.project.domain.TcCaseStep;
import com.laigeoffer.pmhub.project.domain.TcLibrary;
import com.laigeoffer.pmhub.project.domain.TcModule;
import com.laigeoffer.pmhub.project.domain.TcPlan;
import com.laigeoffer.pmhub.project.domain.TcPlanCase;
import com.laigeoffer.pmhub.project.domain.dto.TestCaseBatchDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestCaseImportGroup;
import com.laigeoffer.pmhub.project.domain.dto.TestCaseSaveDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestModuleMoveDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestModuleSaveDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestStepDTO;
import com.laigeoffer.pmhub.project.domain.vo.test.TestCaseExportVO;
import com.laigeoffer.pmhub.project.mapper.TcCaseMapper;
import com.laigeoffer.pmhub.project.mapper.TcCasePropertyValueMapper;
import com.laigeoffer.pmhub.project.mapper.TcCaseStepMapper;
import com.laigeoffer.pmhub.project.mapper.TcModuleMapper;
import com.laigeoffer.pmhub.project.mapper.TcPlanCaseMapper;
import com.laigeoffer.pmhub.project.mapper.TcPlanMapper;
import com.laigeoffer.pmhub.project.service.ITestCaseService;
import com.laigeoffer.pmhub.project.service.test.TestAccessGuard;
import com.laigeoffer.pmhub.project.service.test.TestCasePropertyService;
import com.laigeoffer.pmhub.project.service.test.TestConstants;
import com.laigeoffer.pmhub.project.service.test.TestLibraryService;
import com.laigeoffer.pmhub.project.service.test.TestWorkItemLinkService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 测试用例库实现：模块树、用例 CRUD、批量、回收站、导入导出数据准备。
 *
 * @author pmhub
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TestCaseServiceImpl implements ITestCaseService {

    private static final int MAX_TITLE_LENGTH = 200;
    private static final int MAX_MODULE_NAME_LENGTH = 120;
    private static final int MAX_STEP_TEXT_LENGTH = 1000;
    private static final int MAX_REMARK_LENGTH = 60000;
    private static final int MAX_VALUE_LENGTH = 4000;
    private static final int CASE_NO_RETRY = 3;

    private final TcCaseMapper caseMapper;
    private final TcCaseStepMapper stepMapper;
    private final TcModuleMapper moduleMapper;
    private final TcCasePropertyValueMapper valueMapper;
    private final TcPlanMapper planMapper;
    private final TcPlanCaseMapper planCaseMapper;
    private final TestLibraryService libraryService;
    private final TestCasePropertyService propertyService;
    private final TestWorkItemLinkService linkService;
    private final TestAccessGuard accessGuard;

    // ==================================================================
    // 模块
    // ==================================================================

    @Override
    public Map<String, Object> moduleTree(String libraryId) {
        TcLibrary library = libraryService.requireLibrary(libraryId);
        accessGuard.assertLibraryPerm(library, TestConstants.PERM_VIEW);

        List<TcModule> modules = moduleMapper.selectList(new LambdaQueryWrapper<TcModule>()
                .eq(TcModule::getLibraryId, libraryId)
                .eq(TcModule::getDeleted, 0)
                .orderByAsc(TcModule::getSortNo)
                .orderByAsc(TcModule::getCreatedTime));
        List<TcCase> cases = caseMapper.selectList(new LambdaQueryWrapper<TcCase>()
                .select(TcCase::getId, TcCase::getModuleId)
                .eq(TcCase::getLibraryId, libraryId)
                .eq(TcCase::getDeleted, 0));

        Map<String, TcModule> map = new LinkedHashMap<>();
        if (modules != null) {
            for (TcModule module : modules) {
                module.setChildren(new ArrayList<>());
                module.setCaseCount(0L);
                map.put(module.getId(), module);
            }
        }
        long unassigned = 0;
        if (cases != null) {
            for (TcCase item : cases) {
                TcModule module = item.getModuleId() == null ? null : map.get(item.getModuleId());
                if (module == null) {
                    unassigned++;
                } else {
                    module.setCaseCount(module.getCaseCount() + 1);
                }
            }
        }
        List<TcModule> roots = new ArrayList<>();
        for (TcModule module : map.values()) {
            String parentId = normalize(module.getParentId());
            if (parentId == null || !map.containsKey(parentId)) {
                roots.add(module);
            } else {
                map.get(parentId).getChildren().add(module);
            }
        }
        for (TcModule root : roots) {
            rollUp(root);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("totalCount", cases == null ? 0 : cases.size());
        result.put("unassignedCount", unassigned);
        result.put("modules", roots);
        return result;
    }

    private long rollUp(TcModule node) {
        long total = node.getCaseCount() == null ? 0 : node.getCaseCount();
        if (node.getChildren() != null) {
            for (TcModule child : node.getChildren()) {
                total += rollUp(child);
            }
        }
        node.setCaseCount(total);
        return total;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public String saveModule(TestModuleSaveDTO dto) {
        if (dto == null) {
            throw new ServiceException("模块信息不能为空");
        }
        String name = dto.getName() == null ? "" : dto.getName().trim();
        if (name.isEmpty()) {
            throw new ServiceException("模块名称不能为空");
        }
        if (name.length() > MAX_MODULE_NAME_LENGTH) {
            throw new ServiceException("模块名称不能超过 " + MAX_MODULE_NAME_LENGTH + " 个字符");
        }
        boolean creating = dto.getId() == null || dto.getId().isBlank();
        TcModule module;
        TcLibrary library;
        if (creating) {
            if (dto.getLibraryId() == null || dto.getLibraryId().isBlank()) {
                throw new ServiceException("所属用例库不能为空");
            }
            library = libraryService.requireLibrary(dto.getLibraryId());
            accessGuard.assertLibraryPerm(library, TestConstants.PERM_MANAGE_MODULE);
            module = new TcModule();
            module.setLibraryId(library.getId());
            module.setDeleted(0);
            module.setCreatedBy(accessGuard.currentUsername());
            module.setCreatedTime(new Date());
        } else {
            module = requireModule(dto.getId());
            library = libraryService.requireLibrary(module.getLibraryId());
            if (dto.getLibraryId() != null && !dto.getLibraryId().isBlank()
                    && !dto.getLibraryId().equals(module.getLibraryId())) {
                throw new ServiceException("不能跨用例库移动模块");
            }
            accessGuard.assertLibraryPerm(library, TestConstants.PERM_MANAGE_MODULE);
        }

        String parentId = normalize(dto.getParentId());
        if (parentId != null) {
            TcModule parent = requireModuleInLibrary(parentId, library.getId());
            if (!creating && isSelfOrDescendant(module.getId(), parent)) {
                throw new ServiceException("不能把模块移动到自身或其子模块下");
            }
            int depth = depthOf(parent) + 1;
            int subtree = creating ? 0 : subtreeHeight(module.getId());
            if (depth + subtree > TestConstants.MAX_MODULE_DEPTH) {
                throw new ServiceException("模块层级最多支持 " + TestConstants.MAX_MODULE_DEPTH + " 层");
            }
        } else if (!creating) {
            int subtree = subtreeHeight(module.getId());
            if (1 + subtree > TestConstants.MAX_MODULE_DEPTH) {
                throw new ServiceException("模块层级最多支持 " + TestConstants.MAX_MODULE_DEPTH + " 层");
            }
        }

        ensureSiblingNameUnique(library.getId(), parentId, name, module.getId());
        module.setParentId(parentId);
        module.setName(name);
        if (dto.getSortNo() != null) {
            module.setSortNo(dto.getSortNo());
        } else if (creating) {
            module.setSortNo(nextModuleSortNo(library.getId(), parentId));
        } else if (module.getSortNo() == null) {
            module.setSortNo(0);
        }
        module.setUpdatedBy(accessGuard.currentUsername());
        module.setUpdatedTime(new Date());
        if (creating) {
            moduleMapper.insert(module);
        } else {
            moduleMapper.updateById(module);
        }
        return module.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteModule(String id) {
        TcModule module = requireModule(id);
        TcLibrary library = libraryService.requireLibrary(module.getLibraryId());
        accessGuard.assertLibraryPerm(library, TestConstants.PERM_MANAGE_MODULE);
        Long childCount = moduleMapper.selectCount(new LambdaQueryWrapper<TcModule>()
                .eq(TcModule::getLibraryId, module.getLibraryId())
                .eq(TcModule::getParentId, module.getId())
                .eq(TcModule::getDeleted, 0));
        if (childCount != null && childCount > 0) {
            throw new ServiceException("该模块下存在子模块，请先删除或移出子模块");
        }
        Long caseCount = caseMapper.selectCount(new LambdaQueryWrapper<TcCase>()
                .eq(TcCase::getLibraryId, module.getLibraryId())
                .eq(TcCase::getModuleId, module.getId())
                .eq(TcCase::getDeleted, 0));
        if (caseCount != null && caseCount > 0) {
            throw new ServiceException("该模块下存在用例，请先移动或删除用例");
        }
        module.setDeleted(1);
        module.setUpdatedBy(accessGuard.currentUsername());
        module.setUpdatedTime(new Date());
        moduleMapper.updateById(module);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void moveModule(TestModuleMoveDTO dto) {
        if (dto == null || dto.getId() == null || dto.getId().isBlank()) {
            throw new ServiceException("模块 ID 不能为空");
        }
        TcModule module = requireModule(dto.getId());
        TcLibrary library = libraryService.requireLibrary(module.getLibraryId());
        accessGuard.assertLibraryPerm(library, TestConstants.PERM_MANAGE_MODULE);
        String parentId = normalize(dto.getParentId());
        int baseDepth = 1;
        if (parentId != null) {
            TcModule parent = requireModuleInLibrary(parentId, library.getId());
            if (isSelfOrDescendant(module.getId(), parent)) {
                throw new ServiceException("不能把模块移动到自身或其子模块下");
            }
            if (parent.getId().equals(module.getId())) {
                throw new ServiceException("不能把模块移动到自身下");
            }
            baseDepth = depthOf(parent) + 1;
        }
        int height = subtreeHeight(module.getId());
        if (baseDepth + height > TestConstants.MAX_MODULE_DEPTH) {
            throw new ServiceException("模块层级最多支持 " + TestConstants.MAX_MODULE_DEPTH + " 层");
        }
        if (dto.getSortNo() == null) {
            dto.setSortNo(nextModuleSortNo(library.getId(), parentId));
        }
        if (!sameParent(module.getParentId(), parentId)) {
            ensureSiblingNameUnique(library.getId(), parentId, module.getName(), module.getId());
        }
        module.setParentId(parentId);
        module.setSortNo(dto.getSortNo());
        module.setUpdatedBy(accessGuard.currentUsername());
        module.setUpdatedTime(new Date());
        moduleMapper.updateById(module);
    }

    private void ensureSiblingNameUnique(String libraryId, String parentId, String name, String excludeId) {
        LambdaQueryWrapper<TcModule> qw = new LambdaQueryWrapper<TcModule>()
                .eq(TcModule::getLibraryId, libraryId)
                .eq(TcModule::getDeleted, 0)
                .eq(TcModule::getName, name)
                .ne(excludeId != null, TcModule::getId, excludeId);
        if (parentId == null) {
            qw.and(w -> w.isNull(TcModule::getParentId).or().eq(TcModule::getParentId, ""));
        } else {
            qw.eq(TcModule::getParentId, parentId);
        }
        Long count = moduleMapper.selectCount(qw);
        if (count != null && count > 0) {
            throw new ServiceException("同级模块下已存在同名模块：" + name);
        }
    }

    private int nextModuleSortNo(String libraryId, String parentId) {
        List<TcModule> siblings = siblings(libraryId, parentId);
        int max = 0;
        for (TcModule sibling : siblings) {
            if (sibling.getSortNo() != null && sibling.getSortNo() > max) {
                max = sibling.getSortNo();
            }
        }
        return max + 1;
    }

    private List<TcModule> siblings(String libraryId, String parentId) {
        LambdaQueryWrapper<TcModule> qw = new LambdaQueryWrapper<TcModule>()
                .eq(TcModule::getLibraryId, libraryId)
                .eq(TcModule::getDeleted, 0);
        if (parentId == null) {
            qw.and(w -> w.isNull(TcModule::getParentId).or().eq(TcModule::getParentId, ""));
        } else {
            qw.eq(TcModule::getParentId, parentId);
        }
        List<TcModule> list = moduleMapper.selectList(qw);
        return list == null ? Collections.emptyList() : list;
    }

    private int depthOf(TcModule module) {
        int depth = 1;
        String parentId = normalize(module.getParentId());
        int guard = 0;
        while (parentId != null && guard++ < 50) {
            TcModule parent = moduleMapper.selectById(parentId);
            if (parent == null || parent.getDeleted() != null && parent.getDeleted() == 1) {
                break;
            }
            depth++;
            parentId = normalize(parent.getParentId());
        }
        return Math.min(depth, TestConstants.MAX_MODULE_DEPTH);
    }

    /** 子树高度（含自身），1 表示没有子模块 */
    private int subtreeHeight(String moduleId) {
        List<TcModule> children = moduleMapper.selectList(new LambdaQueryWrapper<TcModule>()
                .eq(TcModule::getParentId, moduleId)
                .eq(TcModule::getDeleted, 0));
        if (children == null || children.isEmpty()) {
            return 1;
        }
        int max = 0;
        for (TcModule child : children) {
            max = Math.max(max, subtreeHeight(child.getId()));
        }
        return 1 + max;
    }

    private boolean isSelfOrDescendant(String moduleId, TcModule candidate) {
        TcModule cursor = candidate;
        int guard = 0;
        while (cursor != null && guard++ < 50) {
            if (moduleId.equals(cursor.getId())) {
                return true;
            }
            String parentId = normalize(cursor.getParentId());
            cursor = parentId == null ? null : moduleMapper.selectById(parentId);
        }
        return false;
    }

    private TcModule requireModule(String id) {
        if (id == null || id.isBlank()) {
            throw new ServiceException("模块 ID 不能为空");
        }
        TcModule module = moduleMapper.selectById(id);
        if (module == null || module.getDeleted() != null && module.getDeleted() == 1) {
            throw new ServiceException("功能模块不存在或已删除");
        }
        return module;
    }

    private TcModule requireModuleInLibrary(String moduleId, String libraryId) {
        TcModule module = requireModule(moduleId);
        if (!libraryId.equals(module.getLibraryId())) {
            throw new ServiceException("功能模块不属于当前用例库");
        }
        return module;
    }

    // ==================================================================
    // 用例
    // ==================================================================

    @Override
    public PageInfo<TcCase> pageCases(int pageNum, int pageSize, String libraryId, String moduleId, Boolean includeSub,
                                      String priority, String caseType, String keyword, String sort) {
        TcLibrary library = libraryService.requireLibrary(libraryId);
        accessGuard.assertLibraryPerm(library, TestConstants.PERM_VIEW);
        int safePageNum = Math.max(1, pageNum);
        int safePageSize = Math.min(200, Math.max(1, pageSize));

        LambdaQueryWrapper<TcCase> qw = new LambdaQueryWrapper<TcCase>()
                .eq(TcCase::getLibraryId, libraryId)
                .eq(TcCase::getDeleted, 0);
        if (TestConstants.MODULE_UNASSIGNED.equals(moduleId)) {
            qw.and(w -> w.isNull(TcCase::getModuleId).or().eq(TcCase::getModuleId, ""));
        } else if (moduleId != null && !moduleId.isBlank()) {
            if (Boolean.TRUE.equals(includeSub)) {
                List<String> ids = subtreeModuleIds(libraryId, moduleId);
                if (ids.isEmpty()) {
                    ids = List.of(moduleId);
                }
                qw.in(TcCase::getModuleId, ids);
            } else {
                qw.eq(TcCase::getModuleId, moduleId);
            }
        }
        if (priority != null && !priority.isBlank()) {
            qw.eq(TcCase::getPriority, priority.trim());
        }
        if (caseType != null && !caseType.isBlank()) {
            qw.eq(TcCase::getCaseType, caseType.trim());
        }
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            qw.and(w -> w.like(TcCase::getCaseNo, kw).or().like(TcCase::getTitle, kw));
        }
        String sortKey = sort == null ? "" : sort.trim();
        if ("priority".equalsIgnoreCase(sortKey)) {
            qw.orderByAsc(TcCase::getPriority).orderByAsc(TcCase::getCaseNo);
        } else if ("createdTime".equalsIgnoreCase(sortKey)) {
            qw.orderByDesc(TcCase::getCreatedTime);
        } else {
            qw.orderByDesc(TcCase::getUpdatedTime);
        }
        PageHelper.startPage(safePageNum, safePageSize);
        List<TcCase> list = caseMapper.selectList(qw);
        PageInfo<TcCase> page = new PageInfo<>(list);
        Map<String, String> moduleNames = moduleNameMap(libraryId);
        for (TcCase item : page.getList()) {
            item.setModuleName(item.getModuleId() == null ? null : moduleNames.get(item.getModuleId()));
        }
        return page;
    }

    @Override
    public TcCase caseDetail(String id) {
        TcCase item = requireCase(id);
        TcLibrary library = libraryService.requireLibrary(item.getLibraryId());
        accessGuard.assertLibraryPerm(library, TestConstants.PERM_VIEW);
        Map<String, String> moduleNames = moduleNameMap(library.getId());
        item.setModuleName(item.getModuleId() == null ? null : moduleNames.get(item.getModuleId()));
        item.setSteps(stepsOfCase(item.getId()));
        item.setPropertyValues(propertyValuesOf(item.getId()));
        item.setWorkItems(linkService.summaries(TestConstants.BIZ_CASE, item.getId()));
        return item;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> saveCase(TestCaseSaveDTO dto) {
        if (dto == null) {
            throw new ServiceException("用例信息不能为空");
        }
        boolean creating = dto.getId() == null || dto.getId().isBlank();
        TcCase entity;
        TcLibrary library;
        if (creating) {
            if (dto.getLibraryId() == null || dto.getLibraryId().isBlank()) {
                throw new ServiceException("所属用例库不能为空");
            }
            library = libraryService.requireLibrary(dto.getLibraryId());
            accessGuard.assertLibraryPerm(library, TestConstants.PERM_CREATE);
            entity = new TcCase();
            entity.setLibraryId(library.getId());
            entity.setDeleted(0);
            entity.setEnabled(1);
            entity.setCreatedBy(accessGuard.currentUsername());
            entity.setCreatedTime(new Date());
        } else {
            entity = requireCase(dto.getId());
            library = libraryService.requireLibrary(entity.getLibraryId());
            accessGuard.assertLibraryPerm(library, TestConstants.PERM_EDIT);
        }

        String title = dto.getTitle() == null ? "" : dto.getTitle().trim();
        if (title.isEmpty()) {
            throw new ServiceException("用例名称不能为空");
        }
        if (title.length() > MAX_TITLE_LENGTH) {
            throw new ServiceException("用例名称不能超过 " + MAX_TITLE_LENGTH + " 个字符");
        }
        String priority = dto.getPriority() == null || dto.getPriority().isBlank()
                ? "P2" : dto.getPriority().trim();
        if (!TestConstants.PRIORITY_CODES.contains(priority)) {
            throw new ServiceException("优先级必须是 P0/P1/P2/P3 之一");
        }
        String caseType = dto.getCaseType() == null || dto.getCaseType().isBlank()
                ? "FUNC" : dto.getCaseType().trim();
        if (!TestConstants.CASE_TYPES.contains(caseType)) {
            throw new ServiceException("用例类型必须是 功能/接口/性能/兼容 之一");
        }
        String precondition = dto.getPrecondition();
        if (precondition != null && precondition.length() > 1000) {
            throw new ServiceException("前置条件不能超过 1000 个字符");
        }
        String remark = dto.getRemark();
        if (remark != null && remark.length() > MAX_REMARK_LENGTH) {
            throw new ServiceException("备注内容过长，请精简后再保存");
        }
        String moduleId = normalize(dto.getModuleId());
        if (moduleId != null) {
            requireModuleInLibrary(moduleId, library.getId());
        }

        Long maintainerId = dto.getMaintainerId();
        String maintainerName = dto.getMaintainerName() == null ? "" : dto.getMaintainerName().trim();
        if (maintainerId == null && maintainerName.isEmpty()) {
            if (creating) {
                maintainerId = accessGuard.currentUserId();
                maintainerName = accessGuard.displayName();
            } else {
                maintainerId = entity.getMaintainerId();
                maintainerName = entity.getMaintainerName();
            }
        } else if (maintainerName.isEmpty()) {
            maintainerName = accessGuard.displayName();
        }
        if (maintainerName.length() > 64) {
            throw new ServiceException("维护人名称不能超过 64 个字符");
        }

        List<TestStepDTO> cleanSteps = cleanSteps(dto.getSteps());
        Map<String, String> customValues = validatePropertyValues(library, dto.getPropertyValues());

        entity.setModuleId(moduleId);
        entity.setTitle(title);
        entity.setPriority(priority);
        entity.setCaseType(caseType);
        entity.setPrecondition(precondition);
        entity.setRemark(remark);
        entity.setMaintainerId(maintainerId);
        entity.setMaintainerName(maintainerName);
        entity.setUpdatedBy(accessGuard.currentUsername());
        entity.setUpdatedTime(new Date());

        if (creating) {
            insertWithCaseNo(entity);
        } else {
            caseMapper.updateById(entity);
        }

        rewriteSteps(entity.getId(), cleanSteps);
        rewritePropertyValues(entity.getId(), customValues);
        linkService.replaceLinks(TestConstants.BIZ_CASE, entity.getId(), dto.getWorkItemIds(), null);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", entity.getId());
        result.put("caseNo", entity.getCaseNo());
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public String copyCase(String id) {
        TcCase source = requireCase(id);
        TcLibrary library = libraryService.requireLibrary(source.getLibraryId());
        accessGuard.assertLibraryPerm(library, TestConstants.PERM_CREATE);
        TcCase copy = doCopy(source, library.getId(), source.getModuleId());
        return copy.getId();
    }

    private TcCase doCopy(TcCase source, String targetLibraryId, String targetModuleId) {
        TcCase copy = new TcCase();
        copy.setLibraryId(targetLibraryId);
        copy.setModuleId(targetModuleId);
        copy.setTitle(source.getTitle());
        copy.setPriority(source.getPriority());
        copy.setCaseType(source.getCaseType());
        copy.setPrecondition(source.getPrecondition());
        copy.setRemark(source.getRemark());
        copy.setMaintainerId(source.getMaintainerId());
        copy.setMaintainerName(source.getMaintainerName());
        copy.setEnabled(source.getEnabled() == null ? 1 : source.getEnabled());
        copy.setDeleted(0);
        copy.setCreatedBy(accessGuard.currentUsername());
        copy.setCreatedTime(new Date());
        copy.setUpdatedBy(accessGuard.currentUsername());
        copy.setUpdatedTime(new Date());
        insertWithCaseNo(copy);

        List<TcCaseStep> steps = stepMapper.selectList(new LambdaQueryWrapper<TcCaseStep>()
                .eq(TcCaseStep::getCaseId, source.getId())
                .orderByAsc(TcCaseStep::getStepNo));
        if (steps != null) {
            for (TcCaseStep step : steps) {
                TcCaseStep copyStep = new TcCaseStep();
                copyStep.setCaseId(copy.getId());
                copyStep.setStepNo(step.getStepNo());
                copyStep.setAction(step.getAction());
                copyStep.setExpected(step.getExpected());
                stepMapper.insert(copyStep);
            }
        }
        List<TcCasePropertyValue> values = valueMapper.selectList(new LambdaQueryWrapper<TcCasePropertyValue>()
                .eq(TcCasePropertyValue::getCaseId, source.getId()));
        if (values != null) {
            for (TcCasePropertyValue value : values) {
                TcCasePropertyValue copyValue = new TcCasePropertyValue();
                copyValue.setCaseId(copy.getId());
                copyValue.setPropertyId(value.getPropertyId());
                copyValue.setValueText(value.getValueText());
                valueMapper.insert(copyValue);
            }
        }
        linkService.copyLinks(TestConstants.BIZ_CASE, source.getId(), TestConstants.BIZ_CASE, copy.getId());
        return copy;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteCase(String id) {
        TcCase entity = requireCase(id);
        TcLibrary library = libraryService.requireLibrary(entity.getLibraryId());
        accessGuard.assertLibraryPerm(library, TestConstants.PERM_DELETE);
        Date now = new Date();
        caseMapper.update(null, new LambdaUpdateWrapper<TcCase>()
                .eq(TcCase::getId, entity.getId())
                .set(TcCase::getDeleted, 1)
                .set(TcCase::getDeletedBy, accessGuard.displayName())
                .set(TcCase::getDeletedTime, now)
                .set(TcCase::getUpdatedBy, accessGuard.currentUsername())
                .set(TcCase::getUpdatedTime, now));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void toggleCase(String id, Integer enabled) {
        TcCase entity = requireCase(id);
        TcLibrary library = libraryService.requireLibrary(entity.getLibraryId());
        accessGuard.assertLibraryPerm(library, TestConstants.PERM_EDIT);
        entity.setEnabled(enabled != null && enabled == 0 ? 0 : 1);
        entity.setUpdatedBy(accessGuard.currentUsername());
        entity.setUpdatedTime(new Date());
        caseMapper.updateById(entity);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> batch(TestCaseBatchDTO dto) {
        if (dto == null || dto.getAction() == null || dto.getAction().isBlank()) {
            throw new ServiceException("批量操作类型不能为空");
        }
        List<String> ids = distinctIds(dto.getIds());
        if (ids.isEmpty()) {
            throw new ServiceException("请选择需要操作的用例");
        }
        String action = dto.getAction().trim().toUpperCase();
        int success = 0;
        int failed = 0;
        int skipped = 0;
        List<String> errors = new ArrayList<>();

        switch (action) {
            case "MOVE": {
                String moduleId = normalize(dto.getModuleId());
                for (String id : ids) {
                    try {
                        TcCase entity = requireCase(id);
                        TcLibrary library = libraryService.requireLibrary(entity.getLibraryId());
                        accessGuard.assertLibraryPerm(library, TestConstants.PERM_EDIT);
                        if (moduleId != null) {
                            requireModuleInLibrary(moduleId, library.getId());
                        }
                        entity.setModuleId(moduleId);
                        entity.setUpdatedBy(accessGuard.currentUsername());
                        entity.setUpdatedTime(new Date());
                        caseMapper.updateById(entity);
                        success++;
                    } catch (ServiceException e) {
                        failed++;
                        errors.add(e.getMessage());
                    }
                }
                break;
            }
            case "COPY": {
                String targetLibraryId = normalize(dto.getLibraryId());
                String targetModuleId = normalize(dto.getModuleId());
                for (String id : ids) {
                    try {
                        TcCase source = requireCase(id);
                        String libId = targetLibraryId == null ? source.getLibraryId() : targetLibraryId;
                        TcLibrary targetLibrary = libraryService.requireLibrary(libId);
                        accessGuard.assertLibraryPerm(targetLibrary, TestConstants.PERM_CREATE);
                        if (targetModuleId != null) {
                            requireModuleInLibrary(targetModuleId, libId);
                        }
                        String moduleForCopy = targetModuleId != null ? targetModuleId
                                : (libId.equals(source.getLibraryId()) ? source.getModuleId() : null);
                        doCopy(source, libId, moduleForCopy);
                        success++;
                    } catch (ServiceException e) {
                        failed++;
                        errors.add(e.getMessage());
                    }
                }
                break;
            }
            case "DELETE": {
                for (String id : ids) {
                    try {
                        deleteCase(id);
                        success++;
                    } catch (ServiceException e) {
                        failed++;
                        errors.add(e.getMessage());
                    }
                }
                break;
            }
            case "LINK_PLAN": {
                if (dto.getPlanId() == null || dto.getPlanId().isBlank()) {
                    throw new ServiceException("请选择要关联的测试计划");
                }
                TcPlan plan = planMapper.selectById(dto.getPlanId());
                if (plan == null || plan.getDeleted() != null && plan.getDeleted() == 1) {
                    throw new ServiceException("测试计划不存在或已删除");
                }
                accessGuard.assertPlanEditable(plan);
                for (String id : ids) {
                    try {
                        TcCase entity = requireCase(id);
                        Long exists = planCaseMapper.selectCount(new LambdaQueryWrapper<TcPlanCase>()
                                .eq(TcPlanCase::getPlanId, plan.getId())
                                .eq(TcPlanCase::getCaseId, entity.getId()));
                        if (exists != null && exists > 0) {
                            skipped++;
                            continue;
                        }
                        snapshotIntoPlan(plan.getId(), entity);
                        success++;
                    } catch (ServiceException e) {
                        failed++;
                        errors.add(e.getMessage());
                    }
                }
                break;
            }
            default:
                throw new ServiceException("不支持的批量操作");
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", success);
        result.put("failed", failed);
        result.put("skipped", skipped);
        result.put("errors", errors.size() > 5 ? errors.subList(0, 5) : errors);
        return result;
    }

    /**
     * 把用例快照进计划（批量关联测试计划、用例导入后复用）。
     */
    private void snapshotIntoPlan(String planId, TcCase entity) {
        TcPlanCase row = new TcPlanCase();
        row.setPlanId(planId);
        row.setCaseId(entity.getId());
        row.setCaseNo(entity.getCaseNo());
        row.setCaseTitle(entity.getTitle());
        row.setPriority(entity.getPriority());
        row.setCaseType(entity.getCaseType());
        Map<String, String> moduleNames = moduleNameMap(entity.getLibraryId());
        row.setModuleName(entity.getModuleId() == null ? null : moduleNames.get(entity.getModuleId()));
        List<TestStepDTO> steps = stepsOfCase(entity.getId());
        row.setStepsJson(JSON.toJSONString(steps));
        row.setResult(TestConstants.RESULT_NOT_EXECUTED);
        row.setExecutorId(entity.getMaintainerId());
        row.setExecutorName(entity.getMaintainerName());
        row.setSortNo(nextPlanCaseSortNo(planId));
        row.setCreatedTime(new Date());
        planCaseMapper.insert(row);
    }

    private int nextPlanCaseSortNo(String planId) {
        List<TcPlanCase> rows = planCaseMapper.selectList(new LambdaQueryWrapper<TcPlanCase>()
                .select(TcPlanCase::getSortNo)
                .eq(TcPlanCase::getPlanId, planId));
        int max = 0;
        if (rows != null) {
            for (TcPlanCase row : rows) {
                if (row.getSortNo() != null && row.getSortNo() > max) {
                    max = row.getSortNo();
                }
            }
        }
        return max + 1;
    }

    // ==================================================================
    // 回收站
    // ==================================================================

    @Override
    public PageInfo<TcCase> recyclePage(int pageNum, int pageSize, String libraryId, String keyword) {
        TcLibrary library = libraryService.requireLibrary(libraryId);
        accessGuard.assertLibraryPerm(library, TestConstants.PERM_VIEW);
        int safePageNum = Math.max(1, pageNum);
        int safePageSize = Math.min(200, Math.max(1, pageSize));

        Map<String, String> moduleNames = moduleNameMap(libraryId);
        LambdaQueryWrapper<TcCase> qw = new LambdaQueryWrapper<TcCase>()
                .eq(TcCase::getLibraryId, libraryId)
                .eq(TcCase::getDeleted, 1);
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            Set<String> matchedModules = new LinkedHashSet<>();
            for (Map.Entry<String, String> entry : moduleNames.entrySet()) {
                if (entry.getValue() != null && entry.getValue().contains(kw)) {
                    matchedModules.add(entry.getKey());
                }
            }
            qw.and(w -> {
                w.like(TcCase::getCaseNo, kw).or().like(TcCase::getTitle, kw).or().like(TcCase::getDeletedBy, kw);
                if (!matchedModules.isEmpty()) {
                    w.or().in(TcCase::getModuleId, matchedModules);
                }
            });
        }
        qw.orderByDesc(TcCase::getDeletedTime);
        PageHelper.startPage(safePageNum, safePageSize);
        List<TcCase> list = caseMapper.selectList(qw);
        PageInfo<TcCase> page = new PageInfo<>(list);
        for (TcCase item : page.getList()) {
            item.setModuleName(item.getModuleId() == null ? null : moduleNames.get(item.getModuleId()));
        }
        return page;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int restoreCases(List<String> ids) {
        List<String> cleaned = distinctIds(ids);
        if (cleaned.isEmpty()) {
            throw new ServiceException("请选择需要还原的用例");
        }
        int restored = 0;
        for (String id : cleaned) {
            TcCase item = caseMapper.selectById(id);
            if (item == null) {
                throw new ServiceException("用例不存在或已被彻底删除");
            }
            TcLibrary library = libraryService.requireLibrary(item.getLibraryId());
            accessGuard.assertLibraryPerm(library, TestConstants.PERM_DELETE);
            if (item.getDeleted() == null || item.getDeleted() == 0) {
                continue;
            }
            Long duplicate = caseMapper.selectCount(new LambdaQueryWrapper<TcCase>()
                    .eq(TcCase::getLibraryId, item.getLibraryId())
                    .eq(TcCase::getCaseNo, item.getCaseNo())
                    .eq(TcCase::getDeleted, 0));
            if (duplicate != null && duplicate > 0) {
                throw new ServiceException("用例库中已存在相同编号的用例，无法还原：" + item.getCaseNo());
            }
            caseMapper.update(null, new LambdaUpdateWrapper<TcCase>()
                    .eq(TcCase::getId, item.getId())
                    .set(TcCase::getDeleted, 0)
                    .set(TcCase::getDeletedBy, null)
                    .set(TcCase::getDeletedTime, null)
                    .set(TcCase::getUpdatedBy, accessGuard.currentUsername())
                    .set(TcCase::getUpdatedTime, new Date()));
            restored++;
        }
        return restored;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int purgeCases(List<String> ids) {
        List<String> cleaned = distinctIds(ids);
        if (cleaned.isEmpty()) {
            throw new ServiceException("请选择需要彻底删除的用例");
        }
        int purged = 0;
        for (String id : cleaned) {
            TcCase item = caseMapper.selectById(id);
            if (item == null) {
                continue;
            }
            TcLibrary library = libraryService.requireLibrary(item.getLibraryId());
            accessGuard.assertLibraryPerm(library, TestConstants.PERM_DELETE);
            purged += purgeOne(item);
        }
        return purged;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int clearRecycle(String libraryId) {
        TcLibrary library = libraryService.requireLibrary(libraryId);
        accessGuard.assertLibraryPerm(library, TestConstants.PERM_DELETE);
        List<TcCase> deleted = caseMapper.selectList(new LambdaQueryWrapper<TcCase>()
                .eq(TcCase::getLibraryId, libraryId)
                .eq(TcCase::getDeleted, 1));
        int count = 0;
        if (deleted != null) {
            for (TcCase item : deleted) {
                count += purgeOne(item);
            }
        }
        return count;
    }

    private int purgeOne(TcCase item) {
        caseMapper.deleteById(item.getId());
        stepMapper.delete(new LambdaQueryWrapper<TcCaseStep>().eq(TcCaseStep::getCaseId, item.getId()));
        valueMapper.delete(new LambdaQueryWrapper<TcCasePropertyValue>().eq(TcCasePropertyValue::getCaseId, item.getId()));
        linkService.removeAllLinks(TestConstants.BIZ_CASE, item.getId());
        return 1;
    }

    // ==================================================================
    // 导入导出
    // ==================================================================

    @Override
    public List<TestCaseExportVO> exportRows(String libraryId, List<String> ids, String moduleId, Boolean includeSub) {
        TcLibrary library = libraryService.requireLibrary(libraryId);
        accessGuard.assertLibraryPerm(library, TestConstants.PERM_VIEW);
        List<TcCase> cases;
        if (ids != null && !ids.isEmpty()) {
            List<String> cleaned = distinctIds(ids);
            cases = caseMapper.selectBatchIds(cleaned);
            cases = cases == null ? new ArrayList<>() : new ArrayList<>(cases);
            cases.removeIf(c -> !libraryId.equals(c.getLibraryId()) || c.getDeleted() != null && c.getDeleted() == 1);
            cases.sort((a, b) -> String.valueOf(a.getCaseNo()).compareTo(String.valueOf(b.getCaseNo())));
        } else {
            LambdaQueryWrapper<TcCase> qw = new LambdaQueryWrapper<TcCase>()
                    .eq(TcCase::getLibraryId, libraryId)
                    .eq(TcCase::getDeleted, 0);
            if (TestConstants.MODULE_UNASSIGNED.equals(moduleId)) {
                qw.and(w -> w.isNull(TcCase::getModuleId).or().eq(TcCase::getModuleId, ""));
            } else if (moduleId != null && !moduleId.isBlank()) {
                if (Boolean.TRUE.equals(includeSub)) {
                    qw.in(TcCase::getModuleId, subtreeModuleIds(libraryId, moduleId));
                } else {
                    qw.eq(TcCase::getModuleId, moduleId);
                }
            }
            qw.orderByAsc(TcCase::getCaseNo);
            cases = caseMapper.selectList(qw);
            if (cases == null) {
                cases = new ArrayList<>();
            }
        }
        Map<String, TcModule> modules = moduleEntityMap(libraryId);
        List<TestCaseExportVO> rows = new ArrayList<>();
        for (TcCase item : cases) {
            String modulePath = buildModulePath(item.getModuleId(), modules);
            List<TestStepDTO> steps = stepsOfCase(item.getId());
            List<Map<String, Object>> links = linkService.summaries(TestConstants.BIZ_CASE, item.getId());
            StringBuilder workItems = new StringBuilder();
            StringBuilder defects = new StringBuilder();
            for (Map<String, Object> link : links) {
                String text = link.get("identifier") + " " + link.get("taskName");
                if (TestConstants.WORK_ITEM_BUG.equals(link.get("workItemType"))) {
                    appendJoin(defects, text);
                } else {
                    appendJoin(workItems, text);
                }
            }
            if (steps.isEmpty()) {
                rows.add(buildExportRow(item, modulePath, null, null, null, workItems.toString(), defects.toString()));
            } else {
                for (int i = 0; i < steps.size(); i++) {
                    TestStepDTO step = steps.get(i);
                    rows.add(buildExportRow(item, modulePath, String.valueOf(i + 1), step.getAction(),
                            step.getExpected(), workItems.toString(), defects.toString()));
                }
            }
        }
        return rows;
    }

    private TestCaseExportVO buildExportRow(TcCase item, String modulePath, String stepNo, String action,
                                            String expected, String workItems, String defects) {
        TestCaseExportVO vo = new TestCaseExportVO();
        vo.setCaseNo(item.getCaseNo());
        vo.setModulePath(modulePath);
        vo.setTitle(item.getTitle());
        vo.setPriority(item.getPriority());
        vo.setCaseType(item.getCaseType());
        vo.setPrecondition(item.getPrecondition());
        vo.setRemark(item.getRemark());
        vo.setStepNo(stepNo);
        vo.setAction(action);
        vo.setExpected(expected);
        vo.setMaintainerName(item.getMaintainerName());
        vo.setWorkItems(workItems);
        vo.setDefects(defects);
        return vo;
    }

    private void appendJoin(StringBuilder sb, String text) {
        if (sb.length() > 0) {
            sb.append("；");
        }
        sb.append(text);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public String importCase(String libraryId, String defaultModuleId, TestCaseImportGroup group) {
        if (group == null || group.getData() == null) {
            throw new ServiceException("导入数据为空");
        }
        TcLibrary library = libraryService.requireLibrary(libraryId);
        accessGuard.assertLibraryPerm(library, TestConstants.PERM_CREATE);
        String moduleId = normalize(defaultModuleId);
        String path = group.getModulePath() == null ? "" : group.getModulePath().trim();
        if (!path.isEmpty()) {
            moduleId = ensureModulePath(library.getId(), path);
        } else if (moduleId != null) {
            requireModuleInLibrary(moduleId, library.getId());
        }
        TestCaseSaveDTO data = group.getData();
        data.setId(null);
        data.setLibraryId(library.getId());
        data.setModuleId(moduleId);
        data.setWorkItemIds(null);
        data.setPropertyValues(null);
        Map<String, Object> saved = saveCase(data);
        return String.valueOf(saved.get("id"));
    }

    /**
     * 按「/」拆分模块路径并逐级查找或创建，超过 12 层抛业务异常。
     */
    private String ensureModulePath(String libraryId, String path) {
        String[] segments = path.split("/");
        String parentId = null;
        int depth = 0;
        for (String raw : segments) {
            String name = raw == null ? "" : raw.trim();
            if (name.isEmpty()) {
                continue;
            }
            if (name.length() > MAX_MODULE_NAME_LENGTH) {
                throw new ServiceException("模块名称不能超过 " + MAX_MODULE_NAME_LENGTH + " 个字符：" + name);
            }
            depth++;
            if (depth > TestConstants.MAX_MODULE_DEPTH) {
                throw new ServiceException("模块路径层级超过 " + TestConstants.MAX_MODULE_DEPTH + " 层：" + path);
            }
            TcModule existing = findModuleByName(libraryId, parentId, name);
            if (existing == null) {
                TcModule created = new TcModule();
                created.setLibraryId(libraryId);
                created.setParentId(parentId);
                created.setName(name);
                created.setSortNo(nextModuleSortNo(libraryId, parentId));
                created.setDeleted(0);
                created.setCreatedBy(accessGuard.currentUsername());
                created.setCreatedTime(new Date());
                created.setUpdatedBy(accessGuard.currentUsername());
                created.setUpdatedTime(new Date());
                moduleMapper.insert(created);
                parentId = created.getId();
            } else {
                parentId = existing.getId();
            }
        }
        return parentId;
    }

    private TcModule findModuleByName(String libraryId, String parentId, String name) {
        LambdaQueryWrapper<TcModule> qw = new LambdaQueryWrapper<TcModule>()
                .eq(TcModule::getLibraryId, libraryId)
                .eq(TcModule::getDeleted, 0)
                .eq(TcModule::getName, name);
        if (parentId == null) {
            qw.and(w -> w.isNull(TcModule::getParentId).or().eq(TcModule::getParentId, ""));
        } else {
            qw.eq(TcModule::getParentId, parentId);
        }
        qw.last("limit 1");
        return moduleMapper.selectOne(qw);
    }

    // ==================================================================
    // 公共辅助
    // ==================================================================

    /**
     * 用例编号：库内递增 TC-001，包含回收站里的编号避免撞唯一键。
     */
    private synchronized String nextCaseNo(String libraryId) {
        List<TcCase> rows = caseMapper.selectList(new LambdaQueryWrapper<TcCase>()
                .select(TcCase::getCaseNo)
                .eq(TcCase::getLibraryId, libraryId));
        int max = 0;
        if (rows != null) {
            for (TcCase row : rows) {
                String no = row.getCaseNo();
                if (no == null) {
                    continue;
                }
                String digits = no.startsWith("TC-") ? no.substring(3) : no.replaceAll("\\D", "");
                try {
                    max = Math.max(max, Integer.parseInt(digits));
                } catch (NumberFormatException ignored) {
                    // 非标准编号不参与计算
                }
            }
        }
        return String.format("TC-%03d", max + 1);
    }

    private void insertWithCaseNo(TcCase entity) {
        for (int attempt = 0; attempt < CASE_NO_RETRY; attempt++) {
            entity.setCaseNo(nextCaseNo(entity.getLibraryId()));
            try {
                caseMapper.insert(entity);
                return;
            } catch (DuplicateKeyException e) {
                if (attempt == CASE_NO_RETRY - 1) {
                    throw new ServiceException("用例编号生成冲突，请重试");
                }
            }
        }
    }

    private List<TestStepDTO> cleanSteps(List<TestStepDTO> steps) {
        List<TestStepDTO> result = new ArrayList<>();
        if (steps == null) {
            return result;
        }
        if (steps.size() > 200) {
            throw new ServiceException("单条用例操作步骤不能超过 200 步");
        }
        for (TestStepDTO step : steps) {
            if (step == null) {
                continue;
            }
            String action = step.getAction() == null ? "" : step.getAction().trim();
            String expected = step.getExpected() == null ? "" : step.getExpected().trim();
            if (action.isEmpty() && expected.isEmpty()) {
                continue;
            }
            if (action.length() > MAX_STEP_TEXT_LENGTH) {
                throw new ServiceException("步骤描述不能超过 " + MAX_STEP_TEXT_LENGTH + " 个字符");
            }
            if (expected.length() > MAX_STEP_TEXT_LENGTH) {
                throw new ServiceException("预期结果不能超过 " + MAX_STEP_TEXT_LENGTH + " 个字符");
            }
            TestStepDTO item = new TestStepDTO();
            item.setStepNo(result.size() + 1);
            item.setAction(action);
            item.setExpected(expected);
            result.add(item);
        }
        return result;
    }

    private void rewriteSteps(String caseId, List<TestStepDTO> steps) {
        stepMapper.delete(new LambdaQueryWrapper<TcCaseStep>().eq(TcCaseStep::getCaseId, caseId));
        for (int i = 0; i < steps.size(); i++) {
            TestStepDTO step = steps.get(i);
            TcCaseStep row = new TcCaseStep();
            row.setCaseId(caseId);
            row.setStepNo(i + 1);
            row.setAction(step.getAction());
            row.setExpected(step.getExpected());
            stepMapper.insert(row);
        }
    }

    private Map<String, String> validatePropertyValues(TcLibrary library, Map<String, String> input) {
        List<TcCaseProperty> properties = propertyService.propertiesOfConfig(library.getPropertyConfigId());
        Map<String, String> customValues = new LinkedHashMap<>();
        if (properties == null) {
            return customValues;
        }
        for (TcCaseProperty property : properties) {
            boolean custom = property.getSystemFlag() != null && property.getSystemFlag() == 0;
            if (!custom) {
                continue;
            }
            String value = input == null ? null : input.get(property.getId());
            value = value == null ? null : value.trim();
            if (value != null && value.length() > MAX_VALUE_LENGTH) {
                throw new ServiceException("属性「" + property.getName() + "」内容过长");
            }
            boolean required = property.getRequired() != null && property.getRequired() == 1;
            boolean enabled = property.getEnabled() == null || property.getEnabled() == 1;
            if (required && enabled && (value == null || value.isEmpty())) {
                throw new ServiceException("请填写必填属性：" + property.getName());
            }
            if (value != null && !value.isEmpty()) {
                customValues.put(property.getId(), value);
            }
        }
        return customValues;
    }

    private void rewritePropertyValues(String caseId, Map<String, String> customValues) {
        valueMapper.delete(new LambdaQueryWrapper<TcCasePropertyValue>()
                .eq(TcCasePropertyValue::getCaseId, caseId));
        for (Map.Entry<String, String> entry : customValues.entrySet()) {
            TcCasePropertyValue row = new TcCasePropertyValue();
            row.setCaseId(caseId);
            row.setPropertyId(entry.getKey());
            row.setValueText(entry.getValue());
            valueMapper.insert(row);
        }
    }

    private Map<String, String> propertyValuesOf(String caseId) {
        List<TcCasePropertyValue> rows = valueMapper.selectList(new LambdaQueryWrapper<TcCasePropertyValue>()
                .eq(TcCasePropertyValue::getCaseId, caseId));
        Map<String, String> map = new LinkedHashMap<>();
        if (rows != null) {
            for (TcCasePropertyValue row : rows) {
                map.put(row.getPropertyId(), row.getValueText());
            }
        }
        return map;
    }

    private List<TestStepDTO> stepsOfCase(String caseId) {
        List<TcCaseStep> rows = stepMapper.selectList(new LambdaQueryWrapper<TcCaseStep>()
                .eq(TcCaseStep::getCaseId, caseId)
                .orderByAsc(TcCaseStep::getStepNo));
        List<TestStepDTO> result = new ArrayList<>();
        if (rows != null) {
            int index = 1;
            for (TcCaseStep row : rows) {
                TestStepDTO step = new TestStepDTO();
                step.setStepNo(index++);
                step.setAction(row.getAction());
                step.setExpected(row.getExpected());
                result.add(step);
            }
        }
        return result;
    }

    private Map<String, String> moduleNameMap(String libraryId) {
        Map<String, String> map = new HashMap<>();
        for (TcModule module : moduleEntityMap(libraryId).values()) {
            map.put(module.getId(), module.getName());
        }
        return map;
    }

    private Map<String, TcModule> moduleEntityMap(String libraryId) {
        List<TcModule> modules = moduleMapper.selectList(new LambdaQueryWrapper<TcModule>()
                .eq(TcModule::getLibraryId, libraryId));
        Map<String, TcModule> map = new LinkedHashMap<>();
        if (modules != null) {
            for (TcModule module : modules) {
                map.put(module.getId(), module);
            }
        }
        return map;
    }

    private String buildModulePath(String moduleId, Map<String, TcModule> modules) {
        if (moduleId == null || !modules.containsKey(moduleId)) {
            return "";
        }
        List<String> parts = new ArrayList<>();
        TcModule cursor = modules.get(moduleId);
        int guard = 0;
        while (cursor != null && guard++ < 50) {
            parts.add(0, cursor.getName());
            String parentId = normalize(cursor.getParentId());
            cursor = parentId == null ? null : modules.get(parentId);
        }
        return String.join("/", parts);
    }

    private List<String> subtreeModuleIds(String libraryId, String rootId) {
        List<String> result = new ArrayList<>();
        if (rootId == null || rootId.isBlank()) {
            return result;
        }
        List<TcModule> modules = moduleMapper.selectList(new LambdaQueryWrapper<TcModule>()
                .eq(TcModule::getLibraryId, libraryId)
                .eq(TcModule::getDeleted, 0));
        if (modules == null) {
            return result;
        }
        Map<String, List<String>> children = new HashMap<>();
        Set<String> allIds = new HashSet<>();
        for (TcModule module : modules) {
            allIds.add(module.getId());
            String parentId = normalize(module.getParentId());
            children.computeIfAbsent(parentId == null ? "" : parentId, k -> new ArrayList<>()).add(module.getId());
        }
        if (allIds.contains(rootId)) {
            result.add(rootId);
        }
        List<String> queue = new ArrayList<>();
        queue.add(rootId);
        int index = 0;
        while (index < queue.size()) {
            String current = queue.get(index++);
            List<String> next = children.get(current);
            if (next != null) {
                for (String id : next) {
                    if (!result.contains(id)) {
                        result.add(id);
                        queue.add(id);
                    }
                }
            }
        }
        return result;
    }

    private TcCase requireCase(String id) {
        if (id == null || id.isBlank()) {
            throw new ServiceException("用例 ID 不能为空");
        }
        TcCase item = caseMapper.selectById(id);
        if (item == null || item.getDeleted() != null && item.getDeleted() == 1) {
            throw new ServiceException("用例不存在或已删除");
        }
        return item;
    }

    private List<String> distinctIds(List<String> ids) {
        List<String> result = new ArrayList<>();
        if (ids == null) {
            return result;
        }
        for (String id : ids) {
            if (id != null && !id.isBlank() && !result.contains(id.trim())) {
                result.add(id.trim());
            }
        }
        if (result.size() > TestConstants.MAX_BATCH_SIZE) {
            throw new ServiceException("一次最多操作 " + TestConstants.MAX_BATCH_SIZE + " 条用例");
        }
        return result;
    }

    private static String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static boolean sameParent(String a, String b) {
        String na = normalize(a);
        String nb = normalize(b);
        return na == null ? nb == null : na.equals(nb);
    }
}