package com.laigeoffer.pmhub.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.laigeoffer.pmhub.api.system.domain.dto.FileCenterRecordDTO;
import com.laigeoffer.pmhub.base.core.core.domain.model.LoginUser;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.storage.FileStorage;
import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import com.laigeoffer.pmhub.system.domain.SysFileRecord;
import com.laigeoffer.pmhub.system.domain.dto.SysFileQuery;
import com.laigeoffer.pmhub.system.domain.vo.FileCenterFileVO;
import com.laigeoffer.pmhub.system.domain.vo.FileCenterPageVO;
import com.laigeoffer.pmhub.system.domain.vo.FileCenterStatsVO;
import com.laigeoffer.pmhub.system.mapper.SysFileRecordMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 文件管理中心统一文件台账与查询服务。
 */
@Service
@RequiredArgsConstructor
public class SysFileRecordService {

    private static final int NOT_DELETED = 0;
    private static final int DELETED = 1;
    private static final String TYPE_PROJECT = "PROJECT";
    private static final String TYPE_APPLY = "APPLY";
    private static final String TYPE_SYSTEM = "SYSTEM";
    private static final String STATUS_MISSING = "MISSING";
    private static final String STATUS_NORMAL = "NORMAL";
    private static final int DEFAULT_PAGE_SIZE = 10;
    private static final int MAX_PAGE_SIZE = 100;
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final SysFileRecordMapper fileRecordMapper;
    private final FileStorage fileStorage;

    /**
     * 登记或更新一条文件台账。相同类型+来源ID 只保留一条记录。
     */
    public void register(FileCenterRecordDTO dto) {
        if (dto == null || StringUtils.isBlank(dto.getFileType()) || StringUtils.isBlank(dto.getSourceId())) {
            throw new ServiceException("文件台账来源不能为空");
        }
        String fileType = normalizeType(dto.getFileType());
        SysFileRecord existing = findBySource(fileType, dto.getSourceId());
        Date now = new Date();
        if (existing == null) {
            SysFileRecord entity = new SysFileRecord();
            entity.setFileType(fileType);
            entity.setSourceId(dto.getSourceId());
            applyDto(entity, dto);
            entity.setDeleted(NOT_DELETED);
            entity.setCreatedTime(dto.getCreatedTime() == null ? now : dto.getCreatedTime());
            entity.setUpdatedTime(now);
            fileRecordMapper.insert(entity);
            return;
        }
        applyDto(existing, dto);
        existing.setDeleted(NOT_DELETED);
        existing.setDeletedTime(null);
        existing.setUpdatedTime(now);
        fileRecordMapper.updateById(existing);
    }

    /**
     * 逻辑移除文件台账，用于业务页面删除文件时同步。
     */
    public void remove(String fileType, String sourceId) {
        if (StringUtils.isBlank(fileType) || StringUtils.isBlank(sourceId)) {
            return;
        }
        LambdaUpdateWrapper<SysFileRecord> wrapper = new LambdaUpdateWrapper<SysFileRecord>()
                .eq(SysFileRecord::getFileType, normalizeType(fileType))
                .eq(SysFileRecord::getSourceId, sourceId)
                .eq(SysFileRecord::getDeleted, NOT_DELETED)
                .set(SysFileRecord::getDeleted, DELETED)
                .set(SysFileRecord::getDeletedTime, new Date())
                .set(SysFileRecord::getUpdatedTime, new Date());
        fileRecordMapper.update(null, wrapper);
    }

    /**
     * 文件管理中心分页查询。非管理员或显式 onlyMine 时强制只查询自己上传的文件。
     * <p>
     * 分页与统计均下推到 SQL，物理文件存在性只对当前页计算；按“正常/缺失”状态筛选时先做轻量
     * 的 id + storage_key 查询判断存在性，再按命中的 id 做 SQL 分页与聚合；列表固定只展示
     * PROJECT / APPLY / SYSTEM 三类文件，排除异步结果 ASYNC_RESULT。
     */
    public FileCenterPageVO page(SysFileQuery query, LoginUser loginUser) {
        SysFileQuery req = query == null ? new SysFileQuery() : query;
        int pageNum = req.getPageNum() == null || req.getPageNum() < 1 ? 1 : req.getPageNum();
        int pageSize = req.getPageSize() == null || req.getPageSize() < 1
                ? DEFAULT_PAGE_SIZE : Math.min(req.getPageSize(), MAX_PAGE_SIZE);
        boolean admin = isAdmin(loginUser);
        boolean onlyMine = Boolean.TRUE.equals(req.getOnlyMine()) || !admin;
        Long currentUserId = loginUser == null ? null : loginUser.getUserId();
        String fileType = normalizeTypeOrNull(req.getFileType());
        String status = normalizeStatus(req.getStatus());

        // 状态筛选依赖物理文件是否存在，先轻量查询 id + storage_key 得到命中 id 集合
        List<String> matchedIds = status == null ? null
                : findIdsByPhysicalStatus(req, onlyMine, currentUserId, fileType, status);

        FileCenterStatsVO stats = buildStats(req, onlyMine, currentUserId, fileType, matchedIds);

        FileCenterPageVO page = new FileCenterPageVO();
        page.setPageNum(pageNum);
        page.setPageSize(pageSize);
        page.setStats(stats);
        page.setTotal(stats.getTotalCount());
        if (matchedIds != null && matchedIds.isEmpty()) {
            page.setList(new ArrayList<>());
            return page;
        }
        QueryWrapper<SysFileRecord> pageWrapper = new QueryWrapper<>();
        applyCommonFilters(pageWrapper, req, onlyMine, currentUserId);
        applyTypeFilter(pageWrapper, fileType);
        if (matchedIds != null) {
            pageWrapper.in("id", matchedIds);
        }
        pageWrapper.orderByDesc("created_time").orderByDesc("id");
        // 总数已由统计 SQL 得出，分页查询不再重复 count
        Page<SysFileRecord> pageRequest = new Page<>(pageNum, pageSize, false);
        Page<SysFileRecord> result = fileRecordMapper.selectPage(pageRequest, pageWrapper);
        page.setList(result.getRecords().stream().map(this::toVO).collect(Collectors.toList()));
        return page;
    }

    /**
     * 组装列表与统计共用的过滤条件：未删除、三类业务文件、上传人、时间范围、关键字。
     */
    private void applyCommonFilters(QueryWrapper<SysFileRecord> wrapper, SysFileQuery req,
                                    boolean onlyMine, Long currentUserId) {
        wrapper.eq("deleted", NOT_DELETED);
        // 文件中心只展示业务文件，排除异步结果 ASYNC_RESULT 等其他类型
        wrapper.in("file_type", TYPE_PROJECT, TYPE_APPLY, TYPE_SYSTEM);
        if (onlyMine && currentUserId != null) {
            wrapper.eq("uploader_id", currentUserId);
        } else if (!onlyMine && req.getUploaderId() != null) {
            wrapper.eq("uploader_id", req.getUploaderId());
        }
        if (StringUtils.isNotBlank(req.getStartDate())) {
            wrapper.ge("created_time", parseStart(req.getStartDate()));
        }
        if (StringUtils.isNotBlank(req.getEndDate())) {
            wrapper.le("created_time", parseEnd(req.getEndDate()));
        }
        if (StringUtils.isNotBlank(req.getKeyword())) {
            String keyword = req.getKeyword().trim();
            wrapper.and(w -> w.like("file_name", keyword).or().like("biz_name", keyword));
        }
    }

    /**
     * 按文件类型筛选，fileType 为空时不过滤。
     */
    private void applyTypeFilter(QueryWrapper<SysFileRecord> wrapper, String fileType) {
        if (fileType != null) {
            wrapper.eq("file_type", fileType);
        }
    }

    /**
     * 轻量查询符合条件的 id 与 storageKey，判断物理文件存在性后返回命中的记录 id。
     */
    private List<String> findIdsByPhysicalStatus(SysFileQuery req, boolean onlyMine, Long currentUserId,
                                                 String fileType, String status) {
        QueryWrapper<SysFileRecord> wrapper = new QueryWrapper<>();
        wrapper.select("id", "storage_key");
        applyCommonFilters(wrapper, req, onlyMine, currentUserId);
        applyTypeFilter(wrapper, fileType);
        List<Map<String, Object>> rows = fileRecordMapper.selectMaps(wrapper);
        List<String> matched = new ArrayList<>();
        boolean wantMissing = STATUS_MISSING.equals(status);
        for (Map<String, Object> row : rows) {
            String id = stringValue(row, "id");
            String storageKey = stringValue(row, "storage_key");
            boolean exists = StringUtils.isNotBlank(storageKey) && fileStorage.exists(storageKey);
            if (wantMissing ? !exists : exists) {
                matched.add(id);
            }
        }
        return matched;
    }

    /**
     * SQL 聚合统计：各业务类型数量，以及当前类型筛选下的总数与总大小。
     */
    private FileCenterStatsVO buildStats(SysFileQuery req, boolean onlyMine, Long currentUserId,
                                         String fileType, List<String> matchedIds) {
        FileCenterStatsVO stats = new FileCenterStatsVO();
        if (matchedIds != null && matchedIds.isEmpty()) {
            return stats;
        }
        QueryWrapper<SysFileRecord> wrapper = new QueryWrapper<>();
        wrapper.select("file_type", "COUNT(*) AS cnt", "COALESCE(SUM(size_bytes), 0) AS size_sum");
        applyCommonFilters(wrapper, req, onlyMine, currentUserId);
        if (matchedIds != null) {
            wrapper.in("id", matchedIds);
        }
        wrapper.groupBy("file_type");
        List<Map<String, Object>> rows = fileRecordMapper.selectMaps(wrapper);
        for (Map<String, Object> row : rows) {
            String type = stringValue(row, "file_type");
            long count = longValue(row, "cnt");
            long size = longValue(row, "size_sum");
            if (TYPE_PROJECT.equals(type)) {
                stats.setProjectCount(count);
            } else if (TYPE_APPLY.equals(type)) {
                stats.setApplyCount(count);
            } else if (TYPE_SYSTEM.equals(type)) {
                stats.setSystemCount(count);
            }
            if (fileType == null || fileType.equals(type)) {
                stats.setTotalCount(stats.getTotalCount() + count);
                stats.setTotalSize(stats.getTotalSize() + size);
            }
        }
        return stats;
    }

    /**
     * 从 selectMaps 结果中按列名取字符串，兼容不同数据库驱动返回的列名大小写。
     */
    private String stringValue(Map<String, Object> row, String column) {
        Object value = mapValue(row, column);
        return value == null ? null : String.valueOf(value);
    }

    /**
     * 从 selectMaps 结果中按列名取长整型，空值返回 0。
     */
    private long longValue(Map<String, Object> row, String column) {
        Object value = mapValue(row, column);
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        return value == null ? 0L : Long.parseLong(String.valueOf(value));
    }

    /**
     * 忽略列名大小写从 Map 中取值。
     */
    private Object mapValue(Map<String, Object> row, String column) {
        if (row == null) {
            return null;
        }
        if (row.containsKey(column)) {
            return row.get(column);
        }
        for (Map.Entry<String, Object> entry : row.entrySet()) {
            if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(column)) {
                return entry.getValue();
            }
        }
        return null;
    }

    public SysFileRecord requireDownloadable(String id, LoginUser loginUser) {
        if (StringUtils.isBlank(id)) {
            throw new ServiceException("文件ID不能为空");
        }
        SysFileRecord record = fileRecordMapper.selectById(id);
        if (record == null || Integer.valueOf(DELETED).equals(record.getDeleted())) {
            throw new ServiceException("文件不存在或已被删除");
        }
        if (!isAdmin(loginUser) && (loginUser == null || !Objects.equals(record.getUploaderId(), loginUser.getUserId()))) {
            throw new ServiceException("无权下载该文件");
        }
        if (StringUtils.isBlank(record.getStorageKey()) || !fileStorage.exists(record.getStorageKey())) {
            throw new ServiceException("文件不存在或已被清理");
        }
        return record;
    }

    public List<Map<String, Object>> listUploaders(LoginUser loginUser) {
        if (!isAdmin(loginUser)) {
            return new ArrayList<>();
        }
        List<SysFileRecord> records = fileRecordMapper.selectList(new LambdaQueryWrapper<SysFileRecord>()
                .eq(SysFileRecord::getDeleted, NOT_DELETED)
                .in(SysFileRecord::getFileType, TYPE_PROJECT, TYPE_APPLY, TYPE_SYSTEM)
                .isNotNull(SysFileRecord::getUploaderId));
        Map<Long, String> uploaderMap = new LinkedHashMap<>();
        records.stream()
                .sorted(Comparator.comparing(SysFileRecord::getCreatedTime, Comparator.nullsLast(Comparator.reverseOrder())))
                .forEach(r -> uploaderMap.putIfAbsent(r.getUploaderId(),
                        StringUtils.isBlank(r.getUploaderName()) ? "用户" + r.getUploaderId() : r.getUploaderName()));
        return uploaderMap.entrySet().stream().map(e -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("userId", e.getKey());
            item.put("userName", e.getValue());
            return item;
        }).collect(Collectors.toList());
    }

    private SysFileRecord findBySource(String fileType, String sourceId) {
        List<SysFileRecord> list = fileRecordMapper.selectList(new LambdaQueryWrapper<SysFileRecord>()
                .eq(SysFileRecord::getFileType, fileType)
                .eq(SysFileRecord::getSourceId, sourceId)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    private void applyDto(SysFileRecord entity, FileCenterRecordDTO dto) {
        entity.setFileName(dto.getFileName());
        entity.setStorageKey(dto.getStorageKey());
        entity.setSizeBytes(dto.getSizeBytes() == null ? 0L : dto.getSizeBytes());
        entity.setExtension(dto.getExtension());
        entity.setContentType(dto.getContentType());
        if (dto.getUploaderId() != null) {
            entity.setUploaderId(dto.getUploaderId());
        }
        if (StringUtils.isNotBlank(dto.getUploaderName())) {
            entity.setUploaderName(dto.getUploaderName());
        }
        if (dto.getBizId() != null) {
            entity.setBizId(dto.getBizId());
        }
        if (dto.getBizName() != null) {
            entity.setBizName(dto.getBizName());
        }
        entity.setVersionNo(dto.getVersionNo());
        entity.setFileUrl(dto.getFileUrl());
    }

    private FileCenterFileVO toVO(SysFileRecord entity) {
        FileCenterFileVO vo = new FileCenterFileVO();
        vo.setId(entity.getId());
        vo.setFileType(entity.getFileType());
        vo.setFileTypeName(typeName(entity.getFileType()));
        vo.setSourceId(entity.getSourceId());
        vo.setFileName(entity.getFileName());
        vo.setStorageKey(entity.getStorageKey());
        vo.setSizeBytes(entity.getSizeBytes());
        vo.setExtension(entity.getExtension());
        vo.setContentType(entity.getContentType());
        vo.setUploaderId(entity.getUploaderId());
        vo.setUploaderName(entity.getUploaderName());
        vo.setBizId(entity.getBizId());
        vo.setBizName(StringUtils.isBlank(entity.getBizName()) ? defaultBizName(entity.getFileType()) : entity.getBizName());
        vo.setVersionNo(entity.getVersionNo());
        vo.setFileUrl(entity.getFileUrl());
        vo.setPhysicalExists(StringUtils.isNotBlank(entity.getStorageKey()) && fileStorage.exists(entity.getStorageKey()));
        vo.setCreatedTime(entity.getCreatedTime() == null ? "" : new SimpleDateFormat("yyyy-MM-dd HH:mm").format(entity.getCreatedTime()));
        return vo;
    }

    private String defaultBizName(String fileType) {
        if (TYPE_SYSTEM.equals(fileType)) {
            return "系统通用文件";
        }
        if (TYPE_APPLY.equals(fileType)) {
            return "未绑定附件";
        }
        return "项目文件";
    }

    private String typeName(String type) {
        if (TYPE_PROJECT.equals(type)) {
            return "项目文件";
        }
        if (TYPE_APPLY.equals(type)) {
            return "申报附件";
        }
        if (TYPE_SYSTEM.equals(type)) {
            return "系统文件";
        }
        return "其他文件";
    }

    public static boolean isAdmin(LoginUser loginUser) {
        if (loginUser == null) {
            return false;
        }
        if (loginUser.getUserId() != null && loginUser.getUserId() == 1L) {
            return true;
        }
        if (loginUser.getRoles() != null && loginUser.getRoles().contains("admin")) {
            return true;
        }
        return loginUser.getPermissions() != null && loginUser.getPermissions().contains("*:*:*");
    }

    private String normalizeType(String type) {
        return type == null ? "" : type.trim().toUpperCase();
    }

    private String normalizeTypeOrNull(String type) {
        if (StringUtils.isBlank(type) || "ALL".equalsIgnoreCase(type.trim())) {
            return null;
        }
        return normalizeType(type);
    }

    private String normalizeStatus(String status) {
        if (StringUtils.isBlank(status) || "ALL".equalsIgnoreCase(status.trim())) {
            return null;
        }
        String normalized = status.trim().toUpperCase();
        if (!STATUS_NORMAL.equals(normalized) && !STATUS_MISSING.equals(normalized)) {
            return null;
        }
        return normalized;
    }

    private Date parseStart(String value) {
        try {
            LocalDate date = LocalDate.parse(value.trim(), DATE_FORMATTER);
            return Date.from(date.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant());
        } catch (Exception e) {
            throw new ServiceException("开始日期格式不正确");
        }
    }

    private Date parseEnd(String value) {
        try {
            LocalDate date = LocalDate.parse(value.trim(), DATE_FORMATTER).plusDays(1);
            return Date.from(date.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant());
        } catch (Exception e) {
            throw new ServiceException("结束日期格式不正确");
        }
    }
}