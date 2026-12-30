package com.laigeoffer.pmhub.project.service.test;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.project.domain.TcCase;
import com.laigeoffer.pmhub.project.domain.TcLibrary;
import com.laigeoffer.pmhub.project.domain.TcLibraryFavorite;
import com.laigeoffer.pmhub.project.domain.TcLibraryPermission;
import com.laigeoffer.pmhub.project.domain.TcModule;
import com.laigeoffer.pmhub.project.domain.dto.TestLibraryFavoriteDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestLibraryPermissionSaveDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestLibrarySaveDTO;
import com.laigeoffer.pmhub.project.domain.dto.TestPermItemDTO;
import com.laigeoffer.pmhub.project.mapper.TcCaseMapper;
import com.laigeoffer.pmhub.project.mapper.TcLibraryFavoriteMapper;
import com.laigeoffer.pmhub.project.mapper.TcLibraryMapper;
import com.laigeoffer.pmhub.project.mapper.TcLibraryPermissionMapper;
import com.laigeoffer.pmhub.project.mapper.TcModuleMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 团队共享用例库：列表、信息维护、收藏、权限与级联删除。
 *
 * @author pmhub
 */
@Service
@RequiredArgsConstructor
public class TestLibraryService {

    private final TcLibraryMapper libraryMapper;
    private final TcLibraryFavoriteMapper favoriteMapper;
    private final TcLibraryPermissionMapper permissionMapper;
    private final TcCaseMapper caseMapper;
    private final TcModuleMapper moduleMapper;
    private final TestCasePropertyService propertyService;
    private final TestAccessGuard accessGuard;

    /**
     * 用例库列表：名称搜索、用例数、当前用户收藏标记。
     */
    public List<TcLibrary> listLibraries(String keyword) {
        LambdaQueryWrapper<TcLibrary> qw = new LambdaQueryWrapper<TcLibrary>()
                .eq(TcLibrary::getDeleted, 0)
                .orderByDesc(TcLibrary::getCreatedTime);
        if (keyword != null && !keyword.isBlank()) {
            qw.like(TcLibrary::getName, keyword.trim());
        }
        List<TcLibrary> libraries = libraryMapper.selectList(qw);
        if (libraries == null) {
            return Collections.emptyList();
        }
        Map<String, Long> counts = countCasesByLibrary();
        Set<String> favorites = favoriteIds();
        for (TcLibrary library : libraries) {
            library.setCaseCount(counts.getOrDefault(library.getId(), 0L));
            library.setFavorite(favorites.contains(library.getId()));
        }
        return libraries;
    }

    /**
     * 用例库详情：基础信息 + 当前使用的属性配置。
     */
    public Map<String, Object> libraryDetail(String id) {
        TcLibrary library = requireLibrary(id);
        accessGuard.assertLibraryPerm(library, TestConstants.PERM_VIEW);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("library", library);
        String configId = library.getPropertyConfigId() == null || library.getPropertyConfigId().isBlank()
                ? TestConstants.DEFAULT_PROPERTY_CONFIG_ID : library.getPropertyConfigId();
        result.put("propertyConfig", propertyService.configDetail(configId));
        return result;
    }

    /**
     * 新建或更新用例库：名称必填、团队内不重名、属性配置必须存在。
     */
    @Transactional(rollbackFor = Exception.class)
    public String saveLibrary(TestLibrarySaveDTO dto) {
        if (dto == null) {
            throw new ServiceException("用例库信息不能为空");
        }
        String name = dto.getName() == null ? "" : dto.getName().trim();
        if (name.isEmpty()) {
            throw new ServiceException("用例库名称不能为空");
        }
        if (name.length() > 120) {
            throw new ServiceException("用例库名称不能超过 120 个字符");
        }
        String configId = dto.getPropertyConfigId() == null || dto.getPropertyConfigId().isBlank()
                ? TestConstants.DEFAULT_PROPERTY_CONFIG_ID : dto.getPropertyConfigId().trim();
        propertyService.requireConfig(configId);

        boolean creating = dto.getId() == null || dto.getId().isBlank();
        TcLibrary library;
        if (creating) {
            library = new TcLibrary();
            library.setDeleted(0);
            library.setCreatedBy(accessGuard.currentUsername());
            library.setCreatedTime(new Date());
        } else {
            library = requireLibrary(dto.getId());
            if (!accessGuard.isAdmin() && !accessGuard.currentUsername().equals(library.getCreatedBy())) {
                throw new ServiceException("只有用例库创建人或管理员可以修改用例库信息");
            }
        }
        Long duplicate = libraryMapper.selectCount(new LambdaQueryWrapper<TcLibrary>()
                .eq(TcLibrary::getName, name)
                .eq(TcLibrary::getDeleted, 0)
                .ne(!creating, TcLibrary::getId, library.getId()));
        if (duplicate != null && duplicate > 0) {
            throw new ServiceException("已存在同名用例库：" + name);
        }
        library.setName(name);
        library.setPropertyConfigId(configId);
        library.setUpdatedBy(accessGuard.currentUsername());
        library.setUpdatedTime(new Date());
        if (creating) {
            libraryMapper.insert(library);
        } else {
            libraryMapper.updateById(library);
        }
        return library.getId();
    }

    /**
     * 删除用例库：级联逻辑删除模块、用例与收藏记录（已加入计划的快照不受影响）。
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteLibrary(String id) {
        TcLibrary library = requireLibrary(id);
        if (!accessGuard.isAdmin() && !accessGuard.currentUsername().equals(library.getCreatedBy())) {
            throw new ServiceException("只有用例库创建人或管理员可以删除用例库");
        }
        library.setDeleted(1);
        library.setUpdatedBy(accessGuard.currentUsername());
        library.setUpdatedTime(new Date());
        libraryMapper.updateById(library);

        Date now = new Date();
        moduleMapper.update(null, new LambdaUpdateWrapper<TcModule>()
                .eq(TcModule::getLibraryId, id)
                .eq(TcModule::getDeleted, 0)
                .set(TcModule::getDeleted, 1)
                .set(TcModule::getUpdatedBy, accessGuard.currentUsername())
                .set(TcModule::getUpdatedTime, now));
        caseMapper.update(null, new LambdaUpdateWrapper<TcCase>()
                .eq(TcCase::getLibraryId, id)
                .eq(TcCase::getDeleted, 0)
                .set(TcCase::getDeleted, 1)
                .set(TcCase::getDeletedBy, accessGuard.currentUsername())
                .set(TcCase::getDeletedTime, now)
                .set(TcCase::getUpdatedBy, accessGuard.currentUsername())
                .set(TcCase::getUpdatedTime, now));
        favoriteMapper.delete(new LambdaQueryWrapper<TcLibraryFavorite>().eq(TcLibraryFavorite::getLibraryId, id));
        permissionMapper.delete(new LambdaQueryWrapper<TcLibraryPermission>().eq(TcLibraryPermission::getLibraryId, id));
    }

    /**
     * 收藏 / 取消收藏用例库。
     */
    @Transactional(rollbackFor = Exception.class)
    public void favorite(TestLibraryFavoriteDTO dto) {
        if (dto == null || dto.getLibraryId() == null || dto.getLibraryId().isBlank()) {
            throw new ServiceException("用例库 ID 不能为空");
        }
        TcLibrary library = requireLibrary(dto.getLibraryId());
        accessGuard.assertLibraryPerm(library, TestConstants.PERM_VIEW);
        Long userId = accessGuard.currentUserId();
        LambdaQueryWrapper<TcLibraryFavorite> qw = new LambdaQueryWrapper<TcLibraryFavorite>()
                .eq(TcLibraryFavorite::getLibraryId, library.getId())
                .eq(TcLibraryFavorite::getUserId, userId);
        boolean favorite = dto.getFavorite() == null || dto.getFavorite();
        if (favorite) {
            Long exists = favoriteMapper.selectCount(qw);
            if (exists == null || exists == 0) {
                TcLibraryFavorite row = new TcLibraryFavorite();
                row.setLibraryId(library.getId());
                row.setUserId(userId);
                row.setCreatedTime(new Date());
                favoriteMapper.insert(row);
            }
        } else {
            favoriteMapper.delete(qw);
        }
    }

    /**
     * 用例库 5 项权限的授权列表，每项权限都返回（无授权时 items 为空）。
     */
    public List<Map<String, Object>> permissionList(String libraryId) {
        TcLibrary library = requireLibrary(libraryId);
        accessGuard.assertLibraryPerm(library, TestConstants.PERM_VIEW);
        return groupPermissions(libraryId);
    }

    /**
     * 保存用例库权限（整组重写），仅创建人或管理员可操作。
     */
    @Transactional(rollbackFor = Exception.class)
    public void savePermissions(TestLibraryPermissionSaveDTO dto) {
        if (dto == null || dto.getLibraryId() == null || dto.getLibraryId().isBlank()) {
            throw new ServiceException("用例库 ID 不能为空");
        }
        TcLibrary library = requireLibrary(dto.getLibraryId());
        if (!accessGuard.isAdmin() && !accessGuard.currentUsername().equals(library.getCreatedBy())) {
            throw new ServiceException("只有用例库创建人或管理员可以维护权限配置");
        }
        permissionMapper.delete(new LambdaQueryWrapper<TcLibraryPermission>()
                .eq(TcLibraryPermission::getLibraryId, library.getId()));
        if (dto.getItems() != null) {
            Set<String> added = new HashSet<>();
            for (TestPermItemDTO item : dto.getItems()) {
                if (item == null) {
                    continue;
                }
                String permCode = item.getPermCode();
                if (permCode == null || !TestConstants.LIBRARY_PERMS.contains(permCode)) {
                    throw new ServiceException("权限编码不合法");
                }
                String subjectType = item.getSubjectType();
                if (!TestConstants.SUBJECT_ROLE.equals(subjectType) && !TestConstants.SUBJECT_USER.equals(subjectType)) {
                    throw new ServiceException("授权对象类型不合法");
                }
                if (item.getSubjectId() == null || item.getSubjectId().isBlank()) {
                    throw new ServiceException("授权对象不能为空");
                }
                String key = permCode + "|" + subjectType + "|" + item.getSubjectId();
                if (!added.add(key)) {
                    continue;
                }
                TcLibraryPermission row = new TcLibraryPermission();
                row.setLibraryId(library.getId());
                row.setPermCode(permCode);
                row.setSubjectType(subjectType);
                row.setSubjectId(item.getSubjectId().trim());
                row.setSubjectName(item.getSubjectName());
                row.setCreatedBy(accessGuard.currentUsername());
                row.setCreatedTime(new Date());
                permissionMapper.insert(row);
            }
        }
    }

    public TcLibrary requireLibrary(String id) {
        if (id == null || id.isBlank()) {
            throw new ServiceException("用例库 ID 不能为空");
        }
        TcLibrary library = libraryMapper.selectById(id);
        if (library == null || library.getDeleted() != null && library.getDeleted() == 1) {
            throw new ServiceException("用例库不存在或已删除");
        }
        return library;
    }

    private List<Map<String, Object>> groupPermissions(String libraryId) {
        List<TcLibraryPermission> rows = permissionMapper.selectList(new LambdaQueryWrapper<TcLibraryPermission>()
                .eq(TcLibraryPermission::getLibraryId, libraryId)
                .orderByAsc(TcLibraryPermission::getCreatedTime));
        Map<String, List<Map<String, Object>>> grouped = new LinkedHashMap<>();
        for (String perm : TestConstants.LIBRARY_PERMS) {
            grouped.put(perm, new ArrayList<>());
        }
        if (rows != null) {
            for (TcLibraryPermission row : rows) {
                List<Map<String, Object>> items = grouped.computeIfAbsent(row.getPermCode(), k -> new ArrayList<>());
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", row.getId());
                item.put("subjectType", row.getSubjectType());
                item.put("subjectId", row.getSubjectId());
                item.put("subjectName", row.getSubjectName());
                items.add(item);
            }
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (Map.Entry<String, List<Map<String, Object>>> entry : grouped.entrySet()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("permCode", entry.getKey());
            item.put("permName", TestAccessGuard.permName(entry.getKey()));
            item.put("items", entry.getValue());
            result.add(item);
        }
        return result;
    }

    private Map<String, Long> countCasesByLibrary() {
        List<TcCase> cases = caseMapper.selectList(new LambdaQueryWrapper<TcCase>()
                .select(TcCase::getLibraryId)
                .eq(TcCase::getDeleted, 0));
        Map<String, Long> counts = new HashMap<>();
        if (cases != null) {
            for (TcCase item : cases) {
                counts.merge(item.getLibraryId(), 1L, Long::sum);
            }
        }
        return counts;
    }

    private Set<String> favoriteIds() {
        List<TcLibraryFavorite> rows = favoriteMapper.selectList(new LambdaQueryWrapper<TcLibraryFavorite>()
                .eq(TcLibraryFavorite::getUserId, accessGuard.currentUserId()));
        Set<String> set = new HashSet<>();
        if (rows != null) {
            for (TcLibraryFavorite row : rows) {
                set.add(row.getLibraryId());
            }
        }
        return set;
    }
}