package com.laigeoffer.pmhub.base.core.async;

import java.io.InputStream;

/**
 * 异步结果文件存储 SPI：落统一存储并登记业务文件表。
 *
 * @author pmhub
 */
public interface AsyncTaskResultFileStore {

    /**
     * 保存结果文件并返回业务文件表 ID。
     *
     * @param taskId    任务ID
     * @param bizType   业务类型
     * @param projectId 关联项目ID，可为空
     * @param userId    上传人ID
     * @param username  上传人名称
     * @param fileName  下载展示文件名
     * @param bizDir    统一存储下的业务子目录
     * @param in        文件流（调用方负责关闭）
     */
    String save(String taskId, String bizType, String projectId, Long userId, String username,
                String fileName, String bizDir, InputStream in);

    /**
     * 打开结果文件，文件不存在或已被清理时抛出业务异常。
     */
    AsyncResultFileHandle open(String fileId);

    /**
     * 删除结果文件（物理文件 + 业务文件表逻辑删），幂等。
     */
    void delete(String fileId);
}