package com.laigeoffer.pmhub.base.core.utils.file;

import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.util.Arrays;
import java.util.Collection;

/**
 * 统一上传文件校验工具。
 * <p>
 * 三服务上传入口统一校验：空文件、文件大小、文件名长度、扩展名白名单，
 * 错误提示统一为中文业务异常。
 *
 * @author pmhub
 */
public final class UploadValidator {

    /** 单个文件最大 50MB。 */
    public static final long DEFAULT_MAX_SIZE = 50L * 1024 * 1024;

    /** 文件名最大长度（字符数）。 */
    public static final int DEFAULT_MAX_FILE_NAME_LENGTH = 200;

    private UploadValidator() {
    }

    /**
     * 使用默认 50MB 限制和默认扩展名白名单校验上传文件。
     *
     * @param file 上传文件
     */
    public static void validate(MultipartFile file) {
        validate(file, MimeTypeUtils.DEFAULT_ALLOWED_EXTENSION, DEFAULT_MAX_SIZE);
    }

    /**
     * 使用默认 50MB 限制和指定扩展名数组校验上传文件。
     *
     * @param file             上传文件
     * @param allowedExtensions 允许的扩展名数组
     */
    public static void validate(MultipartFile file, String[] allowedExtensions) {
        validate(file, allowedExtensions, DEFAULT_MAX_SIZE);
    }

    /**
     * 使用默认 50MB 限制和指定扩展名集合校验上传文件。
     *
     * @param file             上传文件
     * @param allowedExtensions 允许的扩展名集合
     */
    public static void validate(MultipartFile file, Collection<String> allowedExtensions) {
        validate(file, allowedExtensions, DEFAULT_MAX_SIZE);
    }

    /**
     * 按指定大小上限与扩展名数组校验上传文件。
     *
     * @param file              上传文件
     * @param allowedExtensions 允许的扩展名数组
     * @param maxSize           允许的最大字节数
     */
    public static void validate(MultipartFile file, String[] allowedExtensions, long maxSize) {
        validate(file, allowedExtensions == null ? null : Arrays.asList(allowedExtensions), maxSize);
    }

    /**
     * 按指定大小上限与扩展名集合校验上传文件。
     *
     * @param file              上传文件
     * @param allowedExtensions 允许的扩展名集合
     * @param maxSize           允许的最大字节数
     */
    public static void validate(MultipartFile file, Collection<String> allowedExtensions, long maxSize) {
        // 空文件直接拒绝
        if (file == null || file.isEmpty()) {
            throw new ServiceException("上传文件不能为空");
        }
        // 文件大小不能超过上限
        if (maxSize > 0 && file.getSize() > maxSize) {
            throw new ServiceException("文件大小超过限制，单个文件不能超过 " + formatSize(maxSize));
        }
        // 原始文件名长度校验
        String originalName = file.getOriginalFilename();
        if (originalName != null && originalName.length() > DEFAULT_MAX_FILE_NAME_LENGTH) {
            throw new ServiceException("文件名过长，请控制在 " + DEFAULT_MAX_FILE_NAME_LENGTH + " 个字符以内");
        }
        // 扩展名必须在白名单内
        validateExtension(StringUtils.isBlank(originalName) ? "" : originalName,
                allowedExtensions == null ? null : allowedExtensions.toArray(new String[0]));
    }

    /**
     * 仅校验文件扩展名是否在白名单内。
     *
     * @param fileName          文件名
     * @param allowedExtensions 允许的扩展名数组
     */
    public static void validateExtension(String fileName, String[] allowedExtensions) {
        // 获取小写扩展名（不含点）
        String extension = FileNameSanitizer.extension(fileName);
        // 白名单为空视为不允许任何文件，避免配置缺失放开全部类型
        if (allowedExtensions == null || allowedExtensions.length == 0) {
            throw new ServiceException("不支持的文件类型：" + (StringUtils.isBlank(extension) ? "无扩展名" : extension));
        }
        // 逐个忽略大小写比较
        for (String allowed : allowedExtensions) {
            if (allowed != null && allowed.trim().equalsIgnoreCase(extension)) {
                return;
            }
        }
        throw new ServiceException("不支持的文件类型：" + (StringUtils.isBlank(extension) ? "无扩展名" : extension));
    }

    /**
     * 仅校验文件扩展名是否在白名单集合内。
     *
     * @param fileName          文件名
     * @param allowedExtensions 允许的扩展名集合
     */
    public static void validateExtension(String fileName, Collection<String> allowedExtensions) {
        if (allowedExtensions == null || allowedExtensions.isEmpty()) {
            throw new ServiceException("不支持的文件类型：" + (StringUtils.isBlank(FileNameSanitizer.extension(fileName))
                    ? "无扩展名" : FileNameSanitizer.extension(fileName)));
        }
        validateExtension(fileName, allowedExtensions.toArray(new String[0]));
    }

    /**
     * 将字节数格式化为 MB 文案。
     *
     * @param bytes 字节数
     * @return 例如 50MB
     */
    private static String formatSize(long bytes) {
        long mb = bytes / 1024 / 1024;
        if (mb > 0 && bytes % (1024 * 1024) == 0) {
            return mb + "MB";
        }
        return (bytes / 1024) + "KB";
    }
}