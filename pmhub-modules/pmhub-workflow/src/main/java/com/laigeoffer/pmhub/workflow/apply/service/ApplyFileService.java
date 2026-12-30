package com.laigeoffer.pmhub.workflow.apply.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.laigeoffer.pmhub.base.core.core.domain.model.LoginUser;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.storage.FileStorage;
import com.laigeoffer.pmhub.base.core.storage.StoreFileRequest;
import com.laigeoffer.pmhub.base.core.storage.StoredFile;
import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import com.laigeoffer.pmhub.base.core.utils.file.FileNameSanitizer;
import com.laigeoffer.pmhub.base.core.utils.file.UploadValidator;
import com.laigeoffer.pmhub.workflow.apply.domain.ApplyFile;
import com.laigeoffer.pmhub.workflow.apply.domain.ProjectApply;
import com.laigeoffer.pmhub.workflow.apply.domain.vo.ApplyFileVO;
import com.laigeoffer.pmhub.workflow.apply.mapper.ApplyFileMapper;
import com.laigeoffer.pmhub.workflow.apply.mapper.ProjectApplyMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 申报附件上传、绑定、列表、下载和删除。
 * <p>
 * 附件权限不直接复用项目成员关系：未绑定临时附件仅上传人可访问；已绑定附件跟随申报单
 * 可见范围（申报人、当前/历史审批人、学校/学院范围角色、管理员）。写操作仅申报人和管理员。
 *
 * @author pmhub
 */
@Slf4j
@RequiredArgsConstructor
@Service
public class ApplyFileService {

    private static final String BIZ_TYPE_APPLY = "apply_attachment";
    private static final String STORAGE_DIR = "workflow/apply";
    private static final int BIND_NO = 0;
    private static final int BIND_YES = 1;
    private static final int LATEST_YES = 1;
    private static final int NOT_DELETED = 0;

    private final ApplyFileMapper applyFileMapper;
    private final ProjectApplyMapper applyMapper;
    private final ApplyScopeResolver scopeResolver;
    private final FileStorage fileStorage;
    private final ApplyFileRegisterService applyFileRegisterService;

    /**
     * 上传未绑定临时附件。此时不校验申报单，因为申报单可能尚未创建。
     */
    public ApplyFileVO upload(MultipartFile file) throws Exception {
        if (file == null || file.isEmpty()) {
            throw new ServiceException("上传文件不能为空");
        }
        // 统一上传校验：大小、扩展名白名单与中文错误提示
        UploadValidator.validate(file);
        String originalName = FileNameSanitizer.sanitize(file.getOriginalFilename());

        LoginUser me = scopeResolver.currentLoginUser();
        StoredFile stored;
        try (InputStream input = file.getInputStream()) {
            stored = fileStorage.store(input, StoreFileRequest.builder()
                    .bizDir(STORAGE_DIR)
                    .originalName(originalName)
                    .contentType(file.getContentType())
                    .build());
        } catch (IOException e) {
            log.error("申报附件读取上传流失败", e);
            throw new ServiceException("文件读取失败，请稍后重试");
        }

        ApplyFile entity = new ApplyFile();
        entity.setBizType(BIZ_TYPE_APPLY);
        entity.setCategory(BIZ_TYPE_APPLY);
        entity.setGroupId(UUID.randomUUID().toString().replace("-", ""));
        entity.setVersionNo(1);
        entity.setIsLatest(LATEST_YES);
        entity.setFileName(originalName);
        entity.setStoredName(stored.getStoredName());
        entity.setStorageKey(stored.getStorageKey());
        entity.setPathName(fileStorage.resolvePath(stored.getStorageKey()).toString());
        entity.setUrl("");
        entity.setFileSize(stored.getSizeBytes());
        entity.setSizeBytes(stored.getSizeBytes());
        entity.setContentType(stored.getContentType());
        entity.setExtension(stored.getExtension());
        entity.setUploaderId(me.getUserId());
        entity.setUploaderName(displayName(me));
        entity.setBindStatus(BIND_NO);
        entity.setDeleted(NOT_DELETED);
        entity.setCreatedBy(me.getUsername());
        entity.setCreatedTime(new Date());
        // 上传即成功，文件中心登记走旁路异步同步
        applyFileRegisterService.markPending(entity);
        applyFileMapper.insert(entity);
        applyFileRegisterService.registerAfterCommit(entity.getId());
        return toVO(entity);
    }

    /**
     * 查询申报单附件。调用方必须具备申报单查看权限。
     */
    public List<ApplyFileVO> listByApplyId(String applyId) {
        ProjectApply apply = requireApply(applyId);
        scopeResolver.checkReadable(apply, scopeResolver.currentLoginUser());

        List<ApplyFile> files = applyFileMapper.selectList(new LambdaQueryWrapper<ApplyFile>()
                .eq(ApplyFile::getApplyId, applyId)
                .eq(ApplyFile::getIsLatest, LATEST_YES)
                .orderByAsc(ApplyFile::getCreatedTime));
        return files.stream().map(this::toVO).collect(Collectors.toList());
    }

    /**
     * 把本次表单保留的附件全量绑定到申报单；列表中移除的旧附件逻辑删除。
     */
    @Transactional(rollbackFor = Exception.class)
    public void bindFiles(String applyId, String attachmentIds) {
        // 旧调用方式没有字段分组，传空分组即可
        bindFilesWithFields(applyId, attachmentIds, Collections.emptyMap());
    }

    /**
     * 按动态表单 upload 字段绑定附件，同时把文件 id 归到对应 fieldKey。
     *
     * @param applyId      申报单 id
     * @param attachmentIds 本次保留的全部附件 id，逗号分隔
     * @param fieldFileMap fieldKey -> 文件 id 列表
     */
    @Transactional(rollbackFor = Exception.class)
    public void bindFilesWithFields(String applyId, String attachmentIds,
                                    Map<String, List<String>> fieldFileMap) {
        ProjectApply apply = requireApply(applyId);
        LoginUser me = scopeResolver.currentLoginUser();
        // 只有可编辑状态才允许改附件绑定
        scopeResolver.checkEditable(apply, me);
        bindFilesWithoutPermissionCheck(applyId, attachmentIds, me.getUserId(), fieldFileMap);
    }

    private void bindFilesWithoutPermissionCheck(String applyId, String attachmentIds,
                                                 Long currentUserId, Map<String, List<String>> fieldFileMap) {
        Set<String> keepIds = splitIds(attachmentIds);
        ProjectApply apply = applyMapper.selectById(applyId);
        // 反查文件 id 对应的表单字段，绑定后详情可按字段分组展示
        Map<String, String> fieldByFileId = new java.util.HashMap<>();
        if (fieldFileMap != null) {
            for (Map.Entry<String, List<String>> entry : fieldFileMap.entrySet()) {
                if (entry.getValue() == null) {
                    continue;
                }
                for (String fileId : entry.getValue()) {
                    fieldByFileId.put(fileId, entry.getKey());
                }
            }
        }

        for (String id : keepIds) {
            ApplyFile file = requireActiveFile(id);
            if (StringUtils.isNotBlank(file.getApplyId()) && !applyId.equals(file.getApplyId())) {
                throw new ServiceException("附件已被其他申报单使用：" + file.getFileName());
            }
            if (StringUtils.isBlank(file.getApplyId())
                    && file.getUploaderId() != null
                    && !Objects.equals(file.getUploaderId(), currentUserId)) {
                throw new ServiceException("不能绑定其他用户上传的临时附件：" + file.getFileName());
            }

            ApplyFile update = new ApplyFile();
            update.setId(id);
            update.setApplyId(applyId);
            update.setBizId(applyId);
            update.setBindStatus(BIND_YES);
            // 动态表单字段存在时同步写入 field_key
            if (fieldByFileId.containsKey(id)) {
                update.setFieldKey(fieldByFileId.get(id));
            }
            update.setUpdatedTime(new Date());
            applyFileMapper.updateById(update);
            file.setApplyId(applyId);
            file.setBizId(applyId);
            file.setBindStatus(BIND_YES);
            // 绑定后业务归属变化，需要重新同步文件中心台账
            applyFileRegisterService.registerAfterCommit(id);
        }

        List<ApplyFile> bound = applyFileMapper.selectList(new LambdaQueryWrapper<ApplyFile>()
                .eq(ApplyFile::getApplyId, applyId));
        for (ApplyFile file : bound) {
            if (!keepIds.contains(file.getId())) {
                deleteFileRecordAndPhysical(file);
            }
        }
    }

    /**
     * 删除单个附件。未绑定附件仅上传人可删；已绑定附件允许上传人或申报维护人删除。
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteFile(String fileId) {
        ApplyFile file = requireActiveFile(fileId);
        LoginUser me = scopeResolver.currentLoginUser();
        if (StringUtils.isBlank(file.getApplyId())) {
            if (!Objects.equals(file.getUploaderId(), me.getUserId())) {
                throw new ServiceException("无权删除该附件");
            }
        } else {
            ProjectApply apply = requireApply(file.getApplyId());
            boolean uploader = Objects.equals(file.getUploaderId(), me.getUserId());
            if (!uploader) {
                scopeResolver.checkEditable(apply, me);
            }
        }
        deleteFileRecordAndPhysical(file);
    }

    /** 删除申报单时连带清理附件；申报删除权限由申报服务保证。 */
    @Transactional(rollbackFor = Exception.class)
    public void deleteByApplyId(String applyId) {
        List<ApplyFile> bound = applyFileMapper.selectList(new LambdaQueryWrapper<ApplyFile>()
                .eq(ApplyFile::getApplyId, applyId));
        for (ApplyFile file : bound) {
            deleteFileRecordAndPhysical(file);
        }
    }

    /**
     * 下载前鉴权并确认物理文件存在。响应流由 Controller 写出，异常不能在响应提交后吞掉。
     */
    public ApplyFile getForDownload(String fileId) {
        ApplyFile file = requireActiveFile(fileId);
        LoginUser me = scopeResolver.currentLoginUser();

        if (StringUtils.isBlank(file.getApplyId())) {
            if (!Objects.equals(file.getUploaderId(), me.getUserId())) {
                throw new ServiceException("无权下载该附件");
            }
        } else {
            ProjectApply apply = requireApply(file.getApplyId());
            scopeResolver.checkReadable(apply, me);
        }

        if (StringUtils.isBlank(file.getStorageKey()) || !fileStorage.exists(file.getStorageKey())) {
            log.error("申报附件物理文件缺失, fileId={}, storageKey={}", fileId, file.getStorageKey());
            throw new ServiceException("附件物理文件不存在或已被清理，请联系管理员");
        }
        return file;
    }

    public InputStream openContent(ApplyFile file) {
        return fileStorage.open(file.getStorageKey());
    }

    private void deleteFileRecordAndPhysical(ApplyFile file) {
        applyFileMapper.deleteById(file.getId());
        if (StringUtils.isNotBlank(file.getStorageKey())) {
            fileStorage.delete(file.getStorageKey());
        }
        applyFileRegisterService.removeFromFileCenter(file.getId());
    }

    /**
     * 手动重试将附件登记到系统文件中心，仅上传人可操作。
     *
     * @param fileId 附件 ID
     * @return 尝试后的登记状态码
     */
    public Integer retryRegister(String fileId) {
        ApplyFile file = requireActiveFile(fileId);
        LoginUser me = scopeResolver.currentLoginUser();
        if (!Objects.equals(file.getUploaderId(), me.getUserId())) {
            throw new ServiceException("仅上传人可以重试同步该附件");
        }
        return applyFileRegisterService.retryNow(fileId);
    }

    private ApplyFile requireActiveFile(String fileId) {
        if (StringUtils.isBlank(fileId)) {
            throw new ServiceException("附件ID不能为空");
        }
        ApplyFile file = applyFileMapper.selectById(fileId);
        if (file == null || Integer.valueOf(1).equals(file.getDeleted())) {
            throw new ServiceException("附件不存在或已被删除");
        }
        return file;
    }

    private ProjectApply requireApply(String applyId) {
        if (StringUtils.isBlank(applyId)) {
            throw new ServiceException("申报单ID不能为空");
        }
        ProjectApply apply = applyMapper.selectById(applyId);
        if (apply == null) {
            throw new ServiceException("申报单不存在或已删除");
        }
        return apply;
    }

    private Set<String> splitIds(String attachmentIds) {
        if (StringUtils.isBlank(attachmentIds)) {
            return Collections.emptySet();
        }
        return Arrays.stream(attachmentIds.split(","))
                .map(String::trim)
                .filter(StringUtils::isNotBlank)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private String displayName(LoginUser me) {
        if (me.getUser() != null && StringUtils.isNotBlank(me.getUser().getNickName())) {
            return me.getUser().getNickName();
        }
        return me.getUsername();
    }

    private ApplyFileVO toVO(ApplyFile entity) {
        ApplyFileVO vo = new ApplyFileVO();
        vo.setId(entity.getId());
        vo.setApplyId(entity.getApplyId());
        vo.setFieldKey(entity.getFieldKey());
        vo.setFileName(entity.getFileName());
        vo.setSizeBytes(entity.getSizeBytes());
        vo.setFileSize(entity.getSizeBytes());
        vo.setExtension(entity.getExtension());
        vo.setContentType(entity.getContentType());
        vo.setCategory(entity.getCategory());
        vo.setGroupId(entity.getGroupId());
        vo.setVersionNo(entity.getVersionNo());
        vo.setIsLatest(entity.getIsLatest());
        vo.setUploaderId(entity.getUploaderId());
        vo.setUploaderName(entity.getUploaderName());
        vo.setBindStatus(entity.getBindStatus());
        // 文件中心登记状态用于前端展示同步徽标
        vo.setRegisterStatus(entity.getRegisterStatus() == null ? 0 : entity.getRegisterStatus());
        vo.setRegisterRetryCount(entity.getRegisterRetryCount());
        vo.setRegisterError(entity.getRegisterError());
        vo.setCreateTime(entity.getCreatedTime());
        return vo;
    }
}
