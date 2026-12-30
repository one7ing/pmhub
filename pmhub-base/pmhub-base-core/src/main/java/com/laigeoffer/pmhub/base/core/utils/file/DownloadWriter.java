package com.laigeoffer.pmhub.base.core.utils.file;

import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import org.springframework.http.MediaType;

import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * 统一下载响应写出工具。
 * <p>
 * 所有文件下载统一使用 application/octet-stream 附件响应头（RFC 5987 文件名编码）、
 * 可选的 Content-Length 以及 8KB 缓冲流式拷贝，避免各 Controller 各写一套响应头。
 *
 * @author pmhub
 */
public final class DownloadWriter {

    private static final int BUFFER_SIZE = 8192;

    private DownloadWriter() {
    }

    /**
     * 将输入流以附件形式流式写入响应。
     *
     * @param response      响应对象
     * @param input         文件输入流（由调用方负责关闭）
     * @param fileName      下载展示文件名
     * @param contentLength 文件字节数，未知时传 null
     * @throws IOException 写响应失败
     */
    public static void writeAttachment(HttpServletResponse response, InputStream input, String fileName,
                                       Long contentLength) throws IOException {
        // 写流之前先统一响应头，便于前端获取文件名和下载进度
        writeHeaders(response, fileName, MediaType.APPLICATION_OCTET_STREAM_VALUE, contentLength);
        OutputStream output = response.getOutputStream();
        byte[] buffer = new byte[BUFFER_SIZE];
        int len;
        while ((len = input.read(buffer)) != -1) {
            output.write(buffer, 0, len);
        }
        output.flush();
    }

    /**
     * 将字节数组以附件形式写入响应。
     *
     * @param response 响应对象
     * @param content  文件内容
     * @param fileName 下载展示文件名
     * @throws IOException 写响应失败
     */
    public static void writeAttachment(HttpServletResponse response, byte[] content, String fileName)
            throws IOException {
        long length = content == null ? 0L : content.length;
        writeHeaders(response, fileName, MediaType.APPLICATION_OCTET_STREAM_VALUE, length);
        OutputStream output = response.getOutputStream();
        if (content != null && content.length > 0) {
            output.write(content);
        }
        output.flush();
    }

    /**
     * 仅设置下载响应头，适用于 EasyExcel 等自行写流到 response 的场景。
     *
     * @param response    响应对象
     * @param fileName    下载展示文件名
     * @param contentType 响应类型，为空时使用 octet-stream
     * @param contentLength 文件字节数，未知时传 null
     * @throws IOException 响应头编码失败
     */
    public static void writeHeaders(HttpServletResponse response, String fileName, String contentType,
                                    Long contentLength) throws IOException {
        response.setContentType(StringUtils.isBlank(contentType)
                ? MediaType.APPLICATION_OCTET_STREAM_VALUE : contentType);
        FileUtils.setAttachmentResponseHeader(response, fileName);
        if (contentLength != null && contentLength >= 0) {
            response.setContentLengthLong(contentLength);
        }
    }

    /**
     * 设置默认附件下载响应头（application/octet-stream）。
     *
     * @param response      响应对象
     * @param fileName      下载展示文件名
     * @param contentLength 文件字节数，未知时传 null
     * @throws IOException 响应头编码失败
     */
    public static void setDownloadHeaders(HttpServletResponse response, String fileName, Long contentLength)
            throws IOException {
        writeHeaders(response, fileName, MediaType.APPLICATION_OCTET_STREAM_VALUE, contentLength);
    }
}