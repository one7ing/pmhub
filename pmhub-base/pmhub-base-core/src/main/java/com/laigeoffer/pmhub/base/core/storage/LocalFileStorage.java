package com.laigeoffer.pmhub.base.core.storage;

import com.laigeoffer.pmhub.base.core.exception.ServiceException;
import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

/**
 * 本地磁盘文件存储。
 * <p>
 * 物理路径不使用原始文件名，避免同名文件互相覆盖；原始文件名只保存在数据库中。
 *
 * @author pmhub
 */
@Slf4j
@Component
public class LocalFileStorage implements FileStorage {

    private static final DateTimeFormatter MONTH_FORMATTER = DateTimeFormatter.ofPattern("yyyyMM");
    private static final String PATH_SEPARATOR = "/";

    private final Path rootPath;

    public LocalFileStorage(
            @Value("${pmhub.file.root:${pmhub.profile:/data/uploadPath}}") String root) {
        this.rootPath = Paths.get(root).toAbsolutePath().normalize();
        try {
            Files.createDirectories(rootPath);
        } catch (IOException e) {
            throw new IllegalStateException("初始化文件存储目录失败: " + rootPath, e);
        }
    }

    @Override
    public StoredFile store(InputStream input, StoreFileRequest request) {
        if (input == null) {
            throw new ServiceException("文件内容不能为空");
        }
        String bizDir = normalizeBizDir(request == null ? null : request.getBizDir());
        String originalName = request == null ? null : request.getOriginalName();
        String contentType = request == null ? null : request.getContentType();
        String extension = extractExtension(originalName);
        String month = LocalDate.now().format(MONTH_FORMATTER);
        String storedName = UUID.randomUUID().toString().replace("-", "")
                + (StringUtils.isBlank(extension) ? "" : "." + extension);
        String storageKey = bizDir + PATH_SEPARATOR + month + PATH_SEPARATOR + storedName;

        Path target = resolvePath(storageKey);
        try {
            Files.createDirectories(target.getParent());
            long size = Files.copy(input, target, StandardCopyOption.REPLACE_EXISTING);
            return StoredFile.builder()
                    .storageKey(storageKey)
                    .storedName(storedName)
                    .sizeBytes(size)
                    .extension(extension)
                    .contentType(contentType)
                    .build();
        } catch (IOException e) {
            deleteQuietly(target);
            log.error("文件落盘失败, storageKey={}", storageKey, e);
            throw new ServiceException("文件保存失败，请稍后重试");
        }
    }

    @Override
    public InputStream open(String storageKey) {
        Path path = resolvePath(storageKey);
        if (!Files.isRegularFile(path)) {
            throw new ServiceException("文件不存在或已被删除");
        }
        try {
            return Files.newInputStream(path);
        } catch (IOException e) {
            log.error("读取文件失败, storageKey={}", storageKey, e);
            throw new ServiceException("文件读取失败，请稍后重试");
        }
    }

    @Override
    public boolean exists(String storageKey) {
        if (StringUtils.isBlank(storageKey)) {
            return false;
        }
        return Files.isRegularFile(resolvePath(storageKey));
    }

    @Override
    public void delete(String storageKey) {
        if (StringUtils.isBlank(storageKey)) {
            return;
        }
        try {
            Files.deleteIfExists(resolvePath(storageKey));
        } catch (IOException e) {
            log.warn("删除物理文件失败, storageKey={}", storageKey, e);
        }
    }

    @Override
    public Path resolvePath(String storageKey) {
        if (StringUtils.isBlank(storageKey)) {
            throw new ServiceException("文件路径不能为空");
        }
        String normalizedKey = storageKey.replace('\\', '/');
        while (normalizedKey.startsWith(PATH_SEPARATOR)) {
            normalizedKey = normalizedKey.substring(1);
        }
        Path resolved = rootPath.resolve(normalizedKey).normalize();
        if (!resolved.startsWith(rootPath)) {
            throw new ServiceException("非法文件路径");
        }
        return resolved;
    }

    private String normalizeBizDir(String bizDir) {
        if (StringUtils.isBlank(bizDir)) {
            return "common";
        }
        String normalized = bizDir.trim().replace('\\', '/');
        String[] parts = normalized.split(PATH_SEPARATOR);
        StringBuilder result = new StringBuilder();
        for (String part : parts) {
            if (StringUtils.isBlank(part) || ".".equals(part) || "..".equals(part)) {
                continue;
            }
            if (result.length() > 0) {
                result.append(PATH_SEPARATOR);
            }
            result.append(part);
        }
        return result.length() == 0 ? "common" : result.toString();
    }

    private String extractExtension(String originalName) {
        if (StringUtils.isBlank(originalName)) {
            return "";
        }
        String fileName = Paths.get(originalName).getFileName().toString();
        int dot = fileName.lastIndexOf('.');
        if (dot < 0 || dot == fileName.length() - 1) {
            return "";
        }
        return fileName.substring(dot + 1).toLowerCase();
    }

    private void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
            // 落盘失败后的清理仅记录原始异常，清理失败不覆盖主异常
        }
    }
}
