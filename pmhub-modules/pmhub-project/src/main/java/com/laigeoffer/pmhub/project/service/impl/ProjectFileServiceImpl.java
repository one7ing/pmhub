package com.laigeoffer.pmhub.project.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.github.pagehelper.PageInfo;
import com.laigeoffer.pmhub.base.core.core.domain.model.LoginUser;
import com.laigeoffer.pmhub.base.core.enums.LogTypeEnum;
import com.laigeoffer.pmhub.base.core.enums.ProjectStatusEnum;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.storage.FileStorage;
import com.laigeoffer.pmhub.base.core.storage.FileStorageProperties;
import com.laigeoffer.pmhub.base.core.storage.StoredFile;
import com.laigeoffer.pmhub.base.core.storage.StoreFileRequest;
import com.laigeoffer.pmhub.base.core.utils.PageLimits;
import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import com.laigeoffer.pmhub.base.core.utils.file.FileNameSanitizer;
import com.laigeoffer.pmhub.base.core.utils.file.UploadValidator;
import com.laigeoffer.pmhub.base.security.utils.SecurityUtils;
import com.laigeoffer.pmhub.project.domain.Project;
import com.laigeoffer.pmhub.project.domain.ProjectFile;
import com.laigeoffer.pmhub.project.domain.vo.project.file.FileVO;
import com.laigeoffer.pmhub.project.domain.vo.project.file.ProjectFileIdsVO;
import com.laigeoffer.pmhub.project.domain.vo.project.file.ProjectFileReqVO;
import com.laigeoffer.pmhub.project.domain.vo.project.file.ProjectFileResVO;
import com.laigeoffer.pmhub.project.domain.vo.project.log.LogVO;
import com.laigeoffer.pmhub.project.enums.FileBizTypeEnum;
import com.laigeoffer.pmhub.project.mapper.ProjectFileMapper;
import com.laigeoffer.pmhub.project.mapper.ProjectMapper;
import com.laigeoffer.pmhub.project.service.FileRegisterService;
import com.laigeoffer.pmhub.project.service.ProjectFileAccessGuard;
import com.laigeoffer.pmhub.project.service.ProjectFileService;
import com.laigeoffer.pmhub.project.service.ProjectLogService;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections4.CollectionUtils;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * 项目文件服务。
 *
 * @author pmhub
 */
@Service
@Slf4j
public class ProjectFileServiceImpl extends ServiceImpl<ProjectFileMapper, ProjectFile> implements ProjectFileService {

    private static final String FILE_TYPE_PROJECT = ProjectStatusEnum.PROJECT.getStatusName();
    private static final Integer NOT_DELETED = 0;
    private static final Integer DELETED = 1;
    private static final Integer LATEST_YES = 1;
    private static final Integer LATEST_NO = 0;
    private static final int COPY_BUFFER_SIZE = 8192;

    private final ProjectFileMapper projectFileMapper;
    private final ProjectMapper projectMapper;
    private final ProjectFileAccessGuard fileAccessGuard;
    private final FileStorage fileStorage;
    private final FileStorageProperties fileStorageProperties;
    private final ProjectLogService projectLogService;
    private final FileRegisterService fileRegisterService;

    public ProjectFileServiceImpl(ProjectFileMapper projectFileMapper,
                                  ProjectMapper projectMapper,
                                  ProjectFileAccessGuard fileAccessGuard,
                                  FileStorage fileStorage,
                                  FileStorageProperties fileStorageProperties,
                                  ProjectLogService projectLogService,
                                  FileRegisterService fileRegisterService) {
        this.projectFileMapper = projectFileMapper;
        this.projectMapper = projectMapper;
        this.fileAccessGuard = fileAccessGuard;
        this.fileStorage = fileStorage;
        this.fileStorageProperties = fileStorageProperties;
        this.projectLogService = projectLogService;
        this.fileRegisterService = fileRegisterService;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FileVO uploadProjectFile(MultipartFile file, String projectId, String category, String groupId) {
        validateUploadFile(file);
        fileAccessGuard.assertProjectMember(projectId);

        String materialCategory = FileBizTypeEnum.normalize(category);
        String originalName = FileNameSanitizer.sanitize(file.getOriginalFilename());
        String fileGroupId = StringUtils.isBlank(groupId) ? newId() : groupId.trim();
        int nextVersion = prepareVersion(projectId, fileGroupId);

        StoredFile storedFile = storeWithRollbackCleanup(file, originalName, materialCategory);
        Date now = new Date();
        Long userId = SecurityUtils.getUserId();
        String username = SecurityUtils.getUsername();
        String uploaderName = currentDisplayName(username);

        ProjectFile entity = new ProjectFile();
        entity.setId(newId());
        entity.setBizType(materialCategory);
        entity.setCategory(materialCategory);
        entity.setProjectId(projectId);
        entity.setPtId(projectId);
        entity.setType(FILE_TYPE_PROJECT);
        entity.setGroupId(fileGroupId);
        entity.setVersion(nextVersion);
        entity.setIsLatest(LATEST_YES);
        entity.setOriginalName(originalName);
        entity.setFileName(originalName);
        entity.setStoredName(storedFile.getStoredName());
        entity.setStorageKey(storedFile.getStorageKey());
        entity.setPathName(fileStorage.resolvePath(storedFile.getStorageKey()).toString());
        entity.setFileUrl("/project/file/download/" + entity.getId());
        entity.setSizeBytes(file.getSize());
        entity.setFileSize(toKilobytes(file.getSize()));
        entity.setContentType(file.getContentType());
        entity.setExtension(storedFile.getExtension());
        entity.setAuditStatus(0);
        entity.setUploaderId(userId);
        entity.setUploaderName(uploaderName);
        entity.setUserId(userId);
        entity.setCreatedBy(username);
        entity.setCreatedTime(now);
        entity.setUpdatedBy(username);
        entity.setUpdatedTime(now);
        entity.setDeleted(NOT_DELETED);
        fileRegisterService.markPending(entity);
        projectFileMapper.insert(entity);

        fileRegisterService.registerAfterCommit(entity.getId());
        recordUploadLog(projectId, username, userId, entity.getFileUrl(), now);

        FileVO vo = new FileVO();
        vo.setProjectFileId(entity.getId());
        vo.setFileName(entity.getFileName());
        vo.setFileUrl(entity.getFileUrl());
        vo.setSizeBytes(entity.getSizeBytes());
        vo.setGroupId(entity.getGroupId());
        vo.setVersionNo(entity.getVersion());
        vo.setCategory(entity.getCategory());
        return vo;
    }

    @Override
    public PageInfo<ProjectFileResVO> queryFileList(ProjectFileReqVO query) {
        if (query == null || StringUtils.isBlank(query.getId())) {
            throw new ServiceException("项目ID不能为空");
        }
        fileAccessGuard.assertProjectMember(query.getId());

        PageLimits.start(query.getPageNum(), query.getPageSize());
        List<ProjectFile> files = projectFileMapper.selectList(buildListWrapper(query));
        List<ProjectFileResVO> rows = files.stream().map(this::toVO).collect(Collectors.toList());
        PageInfo<ProjectFile> sourcePage = new PageInfo<>(files);
        PageInfo<ProjectFileResVO> resultPage = new PageInfo<>();
        BeanUtils.copyProperties(sourcePage, resultPage, "list");
        resultPage.setList(rows);
        return resultPage;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteFileList(ProjectFileIdsVO idsVO) {
        if (idsVO == null || CollectionUtils.isEmpty(idsVO.getFileVOList())) {
            throw new ServiceException("未选择需要删除的文件");
        }
        List<String> ids = idsVO.getFileVOList().stream()
                .map(FileVO::getProjectFileId)
                .filter(StringUtils::isNotBlank)
                .distinct()
                .collect(Collectors.toList());
        if (CollectionUtils.isEmpty(ids)) {
            throw new ServiceException("未选择需要删除的文件");
        }

        List<ProjectFile> files = projectFileMapper.selectBatchIds(ids).stream()
                .filter(f -> NOT_DELETED.equals(f.getDeleted()))
                .collect(Collectors.toList());
        if (CollectionUtils.isEmpty(files)) {
            throw new ServiceException("文件不存在或已删除");
        }

        Date now = new Date();
        String username = SecurityUtils.getUsername();
        List<String> storageKeys = new ArrayList<>();
        for (ProjectFile file : files) {
            fileAccessGuard.assertFileManageable(file);
            storageKeys.add(file.getStorageKey());

            projectFileMapper.update(null, new LambdaUpdateWrapper<ProjectFile>()
                    .eq(ProjectFile::getId, file.getId())
                    .set(ProjectFile::getDeleted, DELETED)
                    .set(ProjectFile::getDeletedTime, now)
                    .set(ProjectFile::getUpdatedBy, username)
                    .set(ProjectFile::getUpdatedTime, now));

            if (LATEST_YES.equals(file.getIsLatest())) {
                promotePreviousVersion(file.getGroupId(), now, username);
            }
            fileRegisterService.removeFromFileCenter(file.getId());
        }
        deletePhysicalAfterCommit(storageKeys);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void rename(ProjectFileReqVO request) {
        if (request == null || StringUtils.isBlank(request.getProjectFileId())) {
            throw new ServiceException("文件ID不能为空");
        }
        if (StringUtils.isBlank(request.getFileName())) {
            throw new ServiceException("文件名称不能为空");
        }
        ProjectFile file = projectFileMapper.selectById(request.getProjectFileId());
        if (file == null || DELETED.equals(file.getDeleted())) {
            throw new ServiceException("文件不存在或已删除");
        }
        fileAccessGuard.assertFileManageable(file);

        String safeName = FileNameSanitizer.sanitize(request.getFileName());
        file.setOriginalName(safeName);
        file.setFileName(safeName);
        file.setUpdatedBy(SecurityUtils.getUsername());
        file.setUpdatedTime(new Date());
        projectFileMapper.updateById(file);
        // 改名后重新同步文件中心台账
        fileRegisterService.registerAfterCommit(file.getId());
    }

    @Override
    public void writeZip(OutputStream out, List<ProjectFile> files) throws IOException {
        Set<String> usedEntryNames = new HashSet<>();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            byte[] buffer = new byte[COPY_BUFFER_SIZE];
            int written = 0;
            for (ProjectFile file : files) {
                if (!fileStorage.exists(file.getStorageKey())) {
                    log.warn("[批量下载] 文件不存在，已跳过: fileId={}, storageKey={}",
                            file.getId(), file.getStorageKey());
                    continue;
                }
                String entryName = FileNameSanitizer.uniqueZipEntryName(usedEntryNames, file.getFileName());
                zip.putNextEntry(new ZipEntry(entryName));
                try (InputStream in = fileStorage.open(file.getStorageKey())) {
                    int len;
                    while ((len = in.read(buffer)) != -1) {
                        zip.write(buffer, 0, len);
                    }
                }
                zip.closeEntry();
                written++;
            }
            if (written == 0) {
                throw new ServiceException("所选文件在服务器上都不存在，请联系管理员");
            }
            zip.finish();
            zip.flush();
        }
    }

    @Override
    public List<ProjectFile> assertDownloadable(List<String> fileIds) {
        if (CollectionUtils.isEmpty(fileIds)) {
            throw new ServiceException("未选择需要下载的文件");
        }
        List<String> distinctIds = fileIds.stream()
                .filter(StringUtils::isNotBlank)
                .distinct()
                .collect(Collectors.toList());
        List<ProjectFile> files = projectFileMapper.selectBatchIds(distinctIds).stream()
                .filter(f -> f.getDeleted() == null || NOT_DELETED.equals(f.getDeleted()))
                .collect(Collectors.toList());
        if (CollectionUtils.isEmpty(files)) {
            throw new ServiceException("文件不存在或已删除");
        }
        for (ProjectFile file : files) {
            fileAccessGuard.assertFileViewable(file);
        }
        return files;
    }

    @Override
    public InputStream openContent(ProjectFile file) {
        if (!existsContent(file)) {
            log.warn("[文件下载] 物理文件缺失: fileId={}, fileName={}, storageKey={}",
                    file == null ? null : file.getId(),
                    file == null ? null : file.getFileName(),
                    file == null ? null : file.getStorageKey());
            throw new ServiceException("文件在服务器上不存在，请联系管理员或重新上传");
        }
        return fileStorage.open(file.getStorageKey());
    }

    @Override
    public boolean existsContent(ProjectFile file) {
        return file != null && StringUtils.isNotBlank(file.getStorageKey())
                && fileStorage.exists(file.getStorageKey());
    }

    @Override
    public List<String> queryLatestFileIds(ProjectFileReqVO query) {
        if (query == null || StringUtils.isBlank(query.getId())) {
            throw new ServiceException("项目ID不能为空");
        }
        fileAccessGuard.assertProjectMember(query.getId());
        List<ProjectFile> files = projectFileMapper.selectList(buildListWrapper(query));
        return files.stream().map(ProjectFile::getId).collect(Collectors.toList());
    }

    private LambdaQueryWrapper<ProjectFile> buildListWrapper(ProjectFileReqVO query) {
        return new LambdaQueryWrapper<ProjectFile>()
                .eq(ProjectFile::getProjectId, query.getId())
                .eq(ProjectFile::getType, FILE_TYPE_PROJECT)
                .eq(ProjectFile::getDeleted, NOT_DELETED)
                .eq(StringUtils.isNotBlank(query.getCategory()), ProjectFile::getCategory,
                        StringUtils.isNotBlank(query.getCategory()) ? FileBizTypeEnum.normalize(query.getCategory()) : null)
                .eq(StringUtils.isNotBlank(query.getGroupId()), ProjectFile::getGroupId, query.getGroupId())
                .like(StringUtils.isNotBlank(query.getFileName()), ProjectFile::getFileName, query.getFileName())
                .eq(query.getIncludeHistory() == null || !query.getIncludeHistory(),
                        ProjectFile::getIsLatest, LATEST_YES)
                .orderByDesc(ProjectFile::getCreatedTime)
                .orderByDesc(ProjectFile::getVersion);
    }

    @Override
    public List<ProjectFileResVO> queryVersions(String projectId, String category) {
        if (StringUtils.isBlank(projectId)) {
            throw new ServiceException("项目ID不能为空");
        }
        fileAccessGuard.assertProjectMember(projectId);
        LambdaQueryWrapper<ProjectFile> wrapper = new LambdaQueryWrapper<ProjectFile>()
                .eq(ProjectFile::getProjectId, projectId)
                .eq(ProjectFile::getType, FILE_TYPE_PROJECT)
                .eq(ProjectFile::getDeleted, NOT_DELETED)
                .eq(StringUtils.isNotBlank(category), ProjectFile::getCategory, FileBizTypeEnum.normalize(category))
                .orderByDesc(ProjectFile::getGroupId)
                .orderByDesc(ProjectFile::getVersion);
        return projectFileMapper.selectList(wrapper).stream().map(this::toVO).collect(Collectors.toList());
    }

    @Override
    public List<ProjectFileResVO> queryVersionsByGroup(String groupId) {
        if (StringUtils.isBlank(groupId)) {
            throw new ServiceException("文件族ID不能为空");
        }
        List<ProjectFile> versions = projectFileMapper.selectList(new LambdaQueryWrapper<ProjectFile>()
                .eq(ProjectFile::getGroupId, groupId)
                .eq(ProjectFile::getDeleted, NOT_DELETED)
                .orderByDesc(ProjectFile::getVersion));
        if (CollectionUtils.isEmpty(versions)) {
            throw new ServiceException("版本不存在或已删除");
        }
        fileAccessGuard.assertFileViewable(versions.get(0));
        return versions.stream().map(this::toVO).collect(Collectors.toList());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void switchLatest(String fileId) {
        if (StringUtils.isBlank(fileId)) {
            throw new ServiceException("文件ID不能为空");
        }
        ProjectFile target = projectFileMapper.selectById(fileId);
        if (target == null || DELETED.equals(target.getDeleted())) {
            throw new ServiceException("文件不存在或已删除");
        }
        fileAccessGuard.assertFileManageable(target);

        Date now = new Date();
        String username = SecurityUtils.getUsername();
        projectFileMapper.update(null, new LambdaUpdateWrapper<ProjectFile>()
                .eq(ProjectFile::getGroupId, target.getGroupId())
                .eq(ProjectFile::getDeleted, NOT_DELETED)
                .set(ProjectFile::getIsLatest, LATEST_NO)
                .set(ProjectFile::getUpdatedBy, username)
                .set(ProjectFile::getUpdatedTime, now));

        target.setIsLatest(LATEST_YES);
        target.setUpdatedBy(username);
        target.setUpdatedTime(now);
        projectFileMapper.updateById(target);
    }

    private void validateUploadFile(MultipartFile file) {
        // 统一上传校验：空文件、50MB 上限、扩展名白名单
        UploadValidator.validate(file, fileStorageProperties.getAllowedExtensions());
    }

    private int prepareVersion(String projectId, String groupId) {
        ProjectFile latest = projectFileMapper.selectOne(new LambdaQueryWrapper<ProjectFile>()
                .eq(ProjectFile::getProjectId, projectId)
                .eq(ProjectFile::getGroupId, groupId)
                .eq(ProjectFile::getDeleted, NOT_DELETED)
                .orderByDesc(ProjectFile::getVersion)
                .last("limit 1"));
        if (latest == null) {
            return 1;
        }
        projectFileMapper.update(null, new LambdaUpdateWrapper<ProjectFile>()
                .eq(ProjectFile::getGroupId, groupId)
                .eq(ProjectFile::getDeleted, NOT_DELETED)
                .set(ProjectFile::getIsLatest, LATEST_NO)
                .set(ProjectFile::getUpdatedTime, new Date()));
        return (latest.getVersion() == null ? 1 : latest.getVersion()) + 1;
    }

    private StoredFile storeWithRollbackCleanup(MultipartFile file, String originalName, String category) {
        try (InputStream in = file.getInputStream()) {
            StoredFile storedFile = fileStorage.store(in, StoreFileRequest.builder()
                    .bizDir("project/" + category)
                    .originalName(originalName)
                    .contentType(file.getContentType())
                    .build());
            registerRollbackCleanup(storedFile.getStorageKey());
            return storedFile;
        } catch (IOException e) {
            log.error("读取上传文件流失败", e);
            throw new ServiceException("文件读取失败，请稍后重试");
        }
    }

    private void registerRollbackCleanup(String storageKey) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    fileStorage.delete(storageKey);
                }
            }
        });
    }

    private void deletePhysicalAfterCommit(List<String> storageKeys) {
        if (CollectionUtils.isEmpty(storageKeys)) {
            return;
        }
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            storageKeys.forEach(fileStorage::delete);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                storageKeys.forEach(fileStorage::delete);
            }
        });
    }

    private void promotePreviousVersion(String groupId, Date now, String username) {
        ProjectFile previous = projectFileMapper.selectOne(new LambdaQueryWrapper<ProjectFile>()
                .eq(ProjectFile::getGroupId, groupId)
                .eq(ProjectFile::getDeleted, NOT_DELETED)
                .orderByDesc(ProjectFile::getVersion)
                .last("limit 1"));
        if (previous == null) {
            return;
        }
        previous.setIsLatest(LATEST_YES);
        previous.setUpdatedBy(username);
        previous.setUpdatedTime(now);
        projectFileMapper.updateById(previous);
    }

    private void recordUploadLog(String projectId, String username, Long userId, String fileUrl, Date now) {
        LogVO logVO = new LogVO();
        logVO.setLogType(LogTypeEnum.DELIVERABLE.getStatus());
        logVO.setOperateType("uploadProjectFile");
        logVO.setType(FILE_TYPE_PROJECT);
        logVO.setPtId(projectId);
        logVO.setProjectId(projectId);
        logVO.setUserId(userId);
        logVO.setContent(fileUrl);
        logVO.setCreatedBy(username);
        logVO.setCreatedTime(now);
        logVO.setUpdatedBy(username);
        logVO.setUpdatedTime(now);
        projectLogService.run(logVO);
    }

    @Override
    public Integer retryRegister(String fileId) {
        if (StringUtils.isBlank(fileId)) {
            throw new ServiceException("文件ID不能为空");
        }
        ProjectFile file = projectFileMapper.selectById(fileId);
        if (file == null || DELETED.equals(file.getDeleted())) {
            throw new ServiceException("文件不存在或已删除");
        }
        fileAccessGuard.assertFileManageable(file);
        return fileRegisterService.retryNow(fileId);
    }

    private String currentDisplayName(String username) {
        LoginUser loginUser = SecurityUtils.getLoginUser();
        if (loginUser != null && loginUser.getUser() != null
                && StringUtils.isNotBlank(loginUser.getUser().getNickName())) {
            return loginUser.getUser().getNickName();
        }
        return username;
    }

    private ProjectFileResVO toVO(ProjectFile entity) {
        ProjectFileResVO vo = new ProjectFileResVO();
        vo.setProjectFileId(entity.getId());
        vo.setFileName(entity.getFileName());
        vo.setUserId(entity.getUserId());
        vo.setNickName(StringUtils.isNotBlank(entity.getUploaderName()) ? entity.getUploaderName() : null);
        vo.setFileSize(entity.getFileSize());
        vo.setSizeBytes(entity.getSizeBytes());
        vo.setCreatedTime(entity.getCreatedTime());
        vo.setType(entity.getType());
        vo.setPtId(entity.getPtId());
        vo.setFileUrl(entity.getFileUrl());
        vo.setVersion(entity.getVersion());
        vo.setIsLatest(entity.getIsLatest());
        vo.setBizType(entity.getCategory());
        vo.setCategory(entity.getCategory());
        vo.setBizTypeName(FileBizTypeEnum.labelOf(entity.getCategory()));
        vo.setAuditStatus(entity.getAuditStatus());
        vo.setTaskId(entity.getTaskId());
        vo.setGroupId(entity.getGroupId());
        vo.setUploaderName(entity.getUploaderName());
        // 文件中心登记状态用于前端展示同步徽标
        vo.setRegisterStatus(entity.getRegisterStatus() == null ? 0 : entity.getRegisterStatus());
        vo.setRegisterRetryCount(entity.getRegisterRetryCount());
        vo.setRegisterError(entity.getRegisterError());
        return vo;
    }

    private BigDecimal toKilobytes(long bytes) {
        return new BigDecimal(String.valueOf(bytes))
                .divide(new BigDecimal("1024"), 2, RoundingMode.HALF_UP);
    }

    private String newId() {
        return UUID.randomUUID().toString().replace("-", "");
    }
}
