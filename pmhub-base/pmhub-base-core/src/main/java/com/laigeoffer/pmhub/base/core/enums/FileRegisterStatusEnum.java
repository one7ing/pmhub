package com.laigeoffer.pmhub.base.core.enums;

/**
 * 业务文件登记到系统文件中心的旁路状态。
 * <p>
 * 上传落库成功即返回，登记由上传后置动作与定时重试任务完成，不阻塞业务上传。
 *
 * @author pmhub
 */
public enum FileRegisterStatusEnum {

    /** 待登记，定时任务会按退避间隔重试。 */
    PENDING(0, "待登记"),
    /** 已成功登记到文件中心。 */
    SUCCESS(1, "已登记"),
    /** 重试超过上限仍失败，需人工重试。 */
    FAILED(2, "登记失败");

    /** 单条文件最大自动重试次数。 */
    public static final int MAX_RETRY = 5;

    /** 重试错误摘要最大长度，与数据库 register_error 列长度一致。 */
    public static final int ERROR_MAX_LENGTH = 500;

    /** 单次扫描最多处理条数，避免任务占用过久。 */
    public static final int RETRY_BATCH_SIZE = 100;

    /** 基础退避秒数，第 n 次失败后等待 base * 2^n 秒。 */
    private static final long BASE_BACKOFF_SECONDS = 60L;

    private final int code;

    private final String label;

    FileRegisterStatusEnum(int code, String label) {
        this.code = code;
        this.label = label;
    }

    public int getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    /**
     * 计算下一次自动重试前需要等待的秒数。
     *
     * @param retryCount 已失败次数
     * @return 退避秒数
     */
    public static long backoffSeconds(int retryCount) {
        // 次数做上限保护，避免位移溢出
        int safeCount = Math.max(0, Math.min(retryCount, MAX_RETRY));
        return BASE_BACKOFF_SECONDS * (1L << safeCount);
    }

    /**
     * 截断错误信息到列长度上限，避免更新失败。
     *
     * @param errorMessage 原始错误信息
     * @return 截断后的错误信息
     */
    public static String truncateError(String errorMessage) {
        if (errorMessage == null) {
            return null;
        }
        return errorMessage.length() > ERROR_MAX_LENGTH ? errorMessage.substring(0, ERROR_MAX_LENGTH) : errorMessage;
    }
}