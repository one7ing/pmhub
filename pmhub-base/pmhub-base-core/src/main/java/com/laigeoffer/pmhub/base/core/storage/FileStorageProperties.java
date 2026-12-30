package com.laigeoffer.pmhub.base.core.storage;

import com.laigeoffer.pmhub.base.core.utils.file.MimeTypeUtils;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 文件中心本地存储和上传限制配置。
 *
 * @author pmhub
 */
@Data
@Component
@ConfigurationProperties(prefix = "pmhub.file")
public class FileStorageProperties {

    /** 本地存储根目录；为空时由 LocalFileStorage 回退到 pmhub.profile。 */
    private String root;

    /** 临时未绑定附件过期时间，单位小时。 */
    private Integer tempExpireHours = 24;

    /** 异步结果保留时间，单位小时。 */
    private Integer resultRetentionHours = 24;

    /** 允许上传的扩展名（不含点，小写）。 */
    private List<String> allowedExtensions = new ArrayList<>(Arrays.asList(MimeTypeUtils.DEFAULT_ALLOWED_EXTENSION));
}
