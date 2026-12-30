package com.laigeoffer.pmhub.gateway.config;

import org.springframework.boot.web.embedded.netty.NettyReactiveWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Netty 服务端解码参数。
 * <p>
 * 默认 {@code maxInitialLineLength = 4096}，URL 超过 4KB 时 Netty 在解码层就抛
 * {@code TooLongHttpLineException}，直接回一个空 body 的 414 然后关闭连接。
 * 客户端只知道"请求失败"，看不出是参数太长。
 * <p>
 * 抬到 16KB 之后，8KB~16KB 的超长 URL 能进到
 * {@link com.laigeoffer.pmhub.gateway.filter.RequestSizeLimitFilter}，
 * 由它返回带中文说明的 414。不要再往上抬：这个长度是每条连接都要预留的读缓冲，
 * 调到 1MB 等于给了一条廉价的内存放大路径。
 * <p>
 * 用 {@link WebServerFactoryCustomizer} 而不是直接声明 {@code NettyServerCustomizer} Bean：
 * 后者在网关这套自动配置下不会被收集，参数改了等于没改（实测日志里仍然是 4096）。
 * 工厂定制器是 Spring Boot 保证会调用的入口。
 *
 * @author pmhub
 */
@Configuration
public class NettyServerConfig {

    /** 请求行（方法 + URI + 协议版本）的读取上限 */
    private static final int MAX_INITIAL_LINE_LENGTH = 16 * 1024;

    /** 请求头上限，默认 8KB，正常请求用不完 */
    private static final int MAX_HEADER_SIZE = 16 * 1024;

    @Bean
    public WebServerFactoryCustomizer<NettyReactiveWebServerFactory> nettyServerCustomizer() {
        return factory -> factory.addServerCustomizers(httpServer -> httpServer
                .httpRequestDecoder(spec -> spec
                        .maxInitialLineLength(MAX_INITIAL_LINE_LENGTH)
                        .maxHeaderSize(MAX_HEADER_SIZE)));
    }
}
