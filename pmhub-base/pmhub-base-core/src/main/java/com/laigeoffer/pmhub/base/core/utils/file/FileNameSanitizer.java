package com.laigeoffer.pmhub.base.core.utils.file;

import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import org.apache.commons.io.FilenameUtils;

import java.util.Collection;
import java.util.Locale;
import java.util.Set;

/**
 * 上传文件名、扩展名和 ZIP entry 名称处理工具。
 * <p>
 * 物理存储使用 UUID，不直接使用原始文件名；这里的清洗结果只用于数据库展示和下载响应头，
 * 避免路径穿越、Windows 非法字符和超长文件名影响下载体验。
 *
 * @author pmhub
 */
public final class FileNameSanitizer {

    private static final String FALLBACK_NAME = "未命名文件";
    private static final int MAX_FILE_NAME_LENGTH = 200;
    private static final String ILLEGAL_NAME_REGEX = "[\\x00-\\x1f\\\\/:*?\"<>|]";

    private FileNameSanitizer() {
    }

    /**
     * 清洗用户上传文件名，只保留文件名部分并替换非法字符。
     */
    public static String sanitize(String originalName) {
        if (StringUtils.isBlank(originalName)) {
            return FALLBACK_NAME;
        }
        String fileName = FilenameUtils.getName(originalName.trim());
        if (StringUtils.isBlank(fileName) || ".".equals(fileName) || "..".equals(fileName)) {
            fileName = FALLBACK_NAME;
        }

        fileName = fileName.replaceAll(ILLEGAL_NAME_REGEX, "_").trim();
        if (StringUtils.isBlank(fileName)) {
            fileName = FALLBACK_NAME;
        }
        return truncatePreserveExtension(fileName);
    }

    /**
     * 返回小写扩展名，不含点；无扩展名时返回空字符串。
     */
    public static String extension(String fileName) {
        if (StringUtils.isBlank(fileName)) {
            return "";
        }
        String extension = FilenameUtils.getExtension(FilenameUtils.getName(fileName));
        return extension == null ? "" : extension.toLowerCase(Locale.ROOT);
    }

    /**
     * 扩展名白名单判断。白名单为空时不允许任何文件，避免配置缺失反而放开全部类型。
     */
    public static boolean isAllowedExtension(String extension, Collection<String> allowedExtensions) {
        if (StringUtils.isBlank(extension) || allowedExtensions == null || allowedExtensions.isEmpty()) {
            return false;
        }
        String normalized = extension.trim().toLowerCase(Locale.ROOT);
        return allowedExtensions.stream()
                .filter(StringUtils::isNotBlank)
                .map(item -> item.trim().toLowerCase(Locale.ROOT))
                .anyMatch(normalized::equals);
    }

    /**
     * 为 ZIP 内同名 entry 生成不重复名称，例如 a.xlsx、a (1).xlsx。
     *
     * @param usedNames 已使用名称集合；方法会把最终名称加入集合
     * @param entryName 期望的 entry 名称
     * @return 去重后的名称
     */
    public static String uniqueZipEntryName(Set<String> usedNames, String entryName) {
        String safeName = sanitize(entryName);
        if (usedNames == null) {
            return safeName;
        }
        if (usedNames.add(safeName)) {
            return safeName;
        }

        String baseName = FilenameUtils.getBaseName(safeName);
        String extension = FilenameUtils.getExtension(safeName);
        String suffix = StringUtils.isBlank(extension) ? "" : "." + extension;
        int sequence = 1;
        String candidate;
        do {
            candidate = baseName + " (" + sequence + ")" + suffix;
            sequence++;
        } while (!usedNames.add(candidate));
        return candidate;
    }

    private static String truncatePreserveExtension(String fileName) {
        if (fileName.length() <= MAX_FILE_NAME_LENGTH) {
            return fileName;
        }
        String extension = FilenameUtils.getExtension(fileName);
        if (StringUtils.isBlank(extension)) {
            return fileName.substring(0, MAX_FILE_NAME_LENGTH);
        }
        String suffix = "." + extension;
        int baseLength = Math.max(1, MAX_FILE_NAME_LENGTH - suffix.length());
        String baseName = FilenameUtils.getBaseName(fileName);
        if (baseName.length() > baseLength) {
            baseName = baseName.substring(0, baseLength);
        }
        return baseName + suffix;
    }
}
