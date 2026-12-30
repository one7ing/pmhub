package com.laigeoffer.pmhub.system.controller;

import com.laigeoffer.pmhub.api.system.domain.dto.FileCenterRecordDTO;
import com.laigeoffer.pmhub.base.core.config.PmhubConfig;
import com.laigeoffer.pmhub.base.core.core.domain.model.LoginUser;
import com.laigeoffer.pmhub.base.security.utils.SecurityUtils;
import com.laigeoffer.pmhub.base.core.constant.Constants;
import com.laigeoffer.pmhub.base.core.core.domain.AjaxResult;
import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.storage.FileStorage;
import com.laigeoffer.pmhub.base.core.storage.FileStorageProperties;
import com.laigeoffer.pmhub.base.core.storage.StoredFile;
import com.laigeoffer.pmhub.base.core.storage.StoreFileRequest;
import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import com.laigeoffer.pmhub.base.core.utils.file.DownloadWriter;
import com.laigeoffer.pmhub.base.core.utils.file.FileNameSanitizer;
import com.laigeoffer.pmhub.base.core.utils.file.FileUtils;
import com.laigeoffer.pmhub.base.core.utils.file.UploadValidator;
import com.laigeoffer.pmhub.system.service.SysFileRecordService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

/**
 * 系统管理通用文件上传/下载。
 * <p>
 * 上传统一走 FileStorage 本地存储，返回网关可访问的相对下载地址，不再暴露 127.0.0.1:6801。
 *
 * @author canghe
 */
@RestController
@RequestMapping("/system/file")
public class FileController {

    private static final Logger log = LoggerFactory.getLogger(FileController.class);
    private static final String FILE_DELIMETER = ",";
    private static final String SYSTEM_FILE_PREFIX = "system/";
    private static final String BIZ_DIR = "system/common";

    private final FileStorage fileStorage;
    private final FileStorageProperties fileStorageProperties;
    private final SysFileRecordService fileRecordService;

    public FileController(FileStorage fileStorage, FileStorageProperties fileStorageProperties,
                          SysFileRecordService fileRecordService) {
        this.fileStorage = fileStorage;
        this.fileStorageProperties = fileStorageProperties;
        this.fileRecordService = fileRecordService;
    }

    /**
     * 通用下载请求。fileName 可以是新的 storageKey（system/...），兼容旧的下载目录相对路径。
     */
    @GetMapping("/download")
    public void fileDownload(String fileName, Boolean delete, HttpServletResponse response, HttpServletRequest request)
            throws IOException {
        if (StringUtils.isBlank(fileName)) {
            throw new ServiceException("文件名不能为空");
        }
        if (fileName.startsWith(SYSTEM_FILE_PREFIX)) {
            if (!fileStorage.exists(fileName)) {
                throw new ServiceException("文件不存在或已被清理");
            }
            String downloadName = fileName.substring(fileName.lastIndexOf('/') + 1);
            try (InputStream input = fileStorage.open(fileName)) {
                DownloadWriter.writeAttachment(response, input, downloadName, resolveSize(fileName));
            }
            return;
        }
        if (!FileUtils.checkAllowDownload(fileName)) {
            throw new ServiceException("文件名称非法，不允许下载");
        }
        String realFileName = System.currentTimeMillis() + fileName.substring(fileName.indexOf("_") + 1);
        String filePath = PmhubConfig.getDownloadPath() + fileName;
        if (!Files.exists(Paths.get(filePath))) {
            throw new ServiceException("文件不存在或已被清理");
        }
        try (InputStream input = new FileInputStream(filePath)) {
            DownloadWriter.writeAttachment(response, input, realFileName, (long) Files.size(Paths.get(filePath)));
        }
        if (Boolean.TRUE.equals(delete)) {
            FileUtils.deleteFile(filePath);
        }
    }

    /**
     * 通用上传请求（单个）。
     */
    @PostMapping("/upload")
    public AjaxResult uploadFile(MultipartFile file) throws IOException {
        StoredFile stored = storeFile(file);
        String originalName = FileNameSanitizer.sanitize(file.getOriginalFilename());
        registerSystemFile(stored, originalName, file.getContentType());
        String downloadUrl = buildDownloadUrl(stored.getStorageKey());
        AjaxResult ajax = AjaxResult.success();
        ajax.put("url", downloadUrl);
        ajax.put("fileName", stored.getStorageKey());
        ajax.put("newFileName", stored.getStoredName());
        ajax.put("originalFilename", originalName);
        ajax.put("sizeBytes", stored.getSizeBytes());
        return ajax;
    }

    /**
     * 通用上传请求（多个）。
     */
    @PostMapping("/uploads")
    public AjaxResult uploadFiles(List<MultipartFile> files) throws IOException {
        if (files == null || files.isEmpty()) {
            throw new ServiceException("请选择需要上传的文件");
        }
        List<String> urls = new ArrayList<>();
        List<String> fileNames = new ArrayList<>();
        List<String> newFileNames = new ArrayList<>();
        List<String> originalFilenames = new ArrayList<>();
        for (MultipartFile file : files) {
            StoredFile stored = storeFile(file);
            String originalName = FileNameSanitizer.sanitize(file.getOriginalFilename());
            registerSystemFile(stored, originalName, file.getContentType());
            urls.add(buildDownloadUrl(stored.getStorageKey()));
            fileNames.add(stored.getStorageKey());
            newFileNames.add(stored.getStoredName());
            originalFilenames.add(originalName);
        }
        AjaxResult ajax = AjaxResult.success();
        ajax.put("urls", StringUtils.join(urls, FILE_DELIMETER));
        ajax.put("fileNames", StringUtils.join(fileNames, FILE_DELIMETER));
        ajax.put("newFileNames", StringUtils.join(newFileNames, FILE_DELIMETER));
        ajax.put("originalFilenames", StringUtils.join(originalFilenames, FILE_DELIMETER));
        return ajax;
    }

    /**
     * 本地资源通用下载（兼容历史 /profile 资源地址）。
     */
    @GetMapping("/download/resource")
    public void resourceDownload(String resource, HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        if (!FileUtils.checkAllowDownload(resource)) {
            throw new ServiceException("资源文件非法，不允许下载");
        }
        String localPath = PmhubConfig.getProfile();
        String downloadPath = localPath + StringUtils.substringAfter(resource, Constants.RESOURCE_PREFIX);
        if (!Files.exists(Paths.get(downloadPath))) {
            throw new ServiceException("资源文件不存在或已被清理");
        }
        String downloadName = StringUtils.substringAfterLast(downloadPath, "/");
        try (InputStream input = new FileInputStream(downloadPath)) {
            DownloadWriter.writeAttachment(response, input, downloadName, (long) Files.size(Paths.get(downloadPath)));
        }
    }

    private StoredFile storeFile(MultipartFile file) throws IOException {
        // 统一上传校验：空文件、50MB 上限、扩展名白名单
        UploadValidator.validate(file, fileStorageProperties.getAllowedExtensions());
        String originalName = FileNameSanitizer.sanitize(file.getOriginalFilename());
        try (InputStream input = file.getInputStream()) {
            return fileStorage.store(input, StoreFileRequest.builder()
                    .bizDir(BIZ_DIR)
                    .originalName(originalName)
                    .contentType(file.getContentType())
                    .build());
        }
    }

    /**
     * 读取已存储文件的字节数，读取失败时返回 null（前端按未知长度展示进度）。
     */
    private Long resolveSize(String storageKey) {
        try {
            Path path = fileStorage.resolvePath(storageKey);
            return path != null && Files.exists(path) ? Files.size(path) : null;
        } catch (Exception e) {
            log.debug("计算存储文件大小失败, storageKey={}", storageKey, e);
            return null;
        }
    }

    private String buildDownloadUrl(String storageKey) {
        return "/system/file/download?fileName=" + URLEncoder.encode(storageKey, StandardCharsets.UTF_8);
    }

    private void registerSystemFile(StoredFile stored, String originalName, String contentType) {
        LoginUser loginUser = SecurityUtils.getLoginUser();
        FileCenterRecordDTO dto = new FileCenterRecordDTO();
        dto.setFileType("SYSTEM");
        dto.setSourceId(stored.getStorageKey());
        dto.setFileName(originalName);
        dto.setStorageKey(stored.getStorageKey());
        dto.setSizeBytes(stored.getSizeBytes());
        dto.setExtension(stored.getExtension());
        dto.setContentType(contentType);
        dto.setBizName("系统通用文件");
        dto.setFileUrl(buildDownloadUrl(stored.getStorageKey()));
        if (loginUser != null) {
            dto.setUploaderId(loginUser.getUserId());
            String displayName = loginUser.getUser() != null && StringUtils.isNotBlank(loginUser.getUser().getNickName())
                    ? loginUser.getUser().getNickName() : loginUser.getUsername();
            dto.setUploaderName(displayName);
        }
        fileRecordService.register(dto);
    }
}