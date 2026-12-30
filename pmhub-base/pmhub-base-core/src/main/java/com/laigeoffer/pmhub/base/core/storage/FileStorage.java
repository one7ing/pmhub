package com.laigeoffer.pmhub.base.core.storage;

import java.io.InputStream;
import java.nio.file.Path;

/**
 * 文件存储抽象。
 * <p>
 * 业务服务只使用 storageKey 读写文件，不直接拼接物理目录；
 * 一期提供本地磁盘实现，后续可增加 MinIO/OSS 实现而不改动业务层。
 *
 * @author pmhub
 */
public interface FileStorage {

    /**
     * 保存文件流。
     *
     * @param input   文件输入流，由调用方负责关闭
     * @param request 存储参数
     * @return 存储结果
     */
    StoredFile store(InputStream input, StoreFileRequest request);

    /**
     * 打开文件输入流。
     *
     * @param storageKey 存储 key
     * @return 文件输入流
     */
    InputStream open(String storageKey);

    /**
     * 文件是否存在。
     */
    boolean exists(String storageKey);

    /**
     * 删除文件；文件不存在时视为删除成功。
     */
    void delete(String storageKey);

    /**
     * 解析为本地绝对路径，仅本地实现使用。
     */
    Path resolvePath(String storageKey);
}
