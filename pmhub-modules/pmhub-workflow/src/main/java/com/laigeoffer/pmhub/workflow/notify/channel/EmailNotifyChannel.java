package com.laigeoffer.pmhub.workflow.notify.channel;

import com.laigeoffer.pmhub.base.core.utils.StringUtils;
import com.laigeoffer.pmhub.workflow.notify.domain.NotifyOutbox;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import javax.mail.internet.AddressException;
import javax.mail.internet.InternetAddress;
import javax.mail.internet.MimeMessage;
import java.io.UnsupportedEncodingException;
import java.text.SimpleDateFormat;
import java.util.Date;

/**
 * 邮件通知渠道。
 * <p>
 * <b>它和企业微信群机器人的关系：</b>群机器人发到一个群，群里所有人都看得到；
 * 邮件发给 {@code receiver_addr} 这一个人，是真正的点对点。两者是互补的，不是替代关系——
 * 通知重要但不必实时的场景走邮件，需要"刷一下就看见"的走群机器人。
 * <p>
 * <b>它比群机器人多一步、少一步：</b>
 * 多一步是要收件地址（所以 {@link #requiresAddress()} 用接口默认值 true，
 * 发件箱会先查 system 服务的 email 字段并回填到 {@code receiver_addr}）；
 * 少一步是不用限速，SMTP 没有 20 条/分钟这种硬限制。
 * <p>
 * <b>正文发两个版本（multipart/alternative）：</b>
 * HTML 版给人看，纯文本版给不支持 HTML 的客户端和反垃圾网关看。
 * 只发 HTML 的邮件被判垃圾的概率明显更高，而纯文本只发的邮件在手机上看很难受。
 * {@link MimeMessageHelper#setText(String, String)} 正好构造这个结构，两行代码的事。
 * <p>
 * <b>超时必须显式配：</b>JavaMail 默认没有连接/读写超时，SMTP 服务器一旦不回包，
 * 线程会挂在那里很久。发件箱 Job 是串行处理一批的，一个卡住会拖垮整批，
 * 所以 {@code spring.mail.properties.mail.smtp.*timeout} 必须配（见 Nacos 配置）。
 *
 * @author pmhub
 */
@Slf4j
@Component
public class EmailNotifyChannel implements NotifyChannel {

    /** 渠道编码。配置里写 EMAIL 就走这个 */
    public static final String CODE = "EMAIL";

    /** 正文截断长度。邮件本身没有硬上限，这里是为了防止异常数据把邮件撑得没法看 */
    private static final int CONTENT_MAX_CHARS = 2000;

    /** RFC 5321 规定邮箱地址总长不超过 254 */
    private static final int ADDR_MAX_LEN = 254;

    /**
     * 用 ObjectProvider 而不是直接注入 JavaMailSender：
     * 没配 {@code spring.mail.host} 时 Spring Boot 不会创建这个 bean，
     * 直接注入会让整个服务起不来。而"没配邮件"不该影响审批主链路。
     */
    private final ObjectProvider<JavaMailSender> mailSenderProvider;

    /** 详情页链接模板，{bizId} 占位。留空则邮件里不带链接 */
    @Value("${pmhub.notify.outbox.mail.link-template:}")
    private String linkTemplate;

    /** 主题前缀，用来在收件箱里一眼看出是系统发的。留空则不加 */
    @Value("${pmhub.notify.outbox.mail.subject-prefix:}")
    private String subjectPrefix;

    /** 发件人地址，一般不用配，默认取 spring.mail.username */
    @Value("${pmhub.notify.outbox.mail.from:}")
    private String fromOverride;

    /**
     * 发件人显示名，收件人在邮箱列表里看到的那个名字。
     * <p>
     * 它只影响 From 头里尖括号外面的部分，真正的地址仍是 {@code spring.mail.username}——
     * SMTP 服务端（QQ 邮箱尤其严格）只认认证账号作为发件地址，随便写别的会被 501/554 拒收，
     * 但显示名可以自由改。
     * <p>
     * 留空则只显示邮箱地址，不显示名字。
     */
    @Value("${pmhub.notify.outbox.mail.from-name:PmHub管理系统}")
    private String fromName;

    /**
     * SMTP 认证账号，通常就是完整邮箱地址。
     * <p>
     * 必须拿它当发件人：{@link MimeMessageHelper} 不设 from 时，生成的邮件<b>根本没有 From 头</b>，
     * QQ 邮箱这类服务端会直接以 554/501 拒收。这个坑本地 mock 测不出来（mock 不校验），
     * 换成真实 SMTP 才炸，所以一定要显式设置。
     */
    @Value("${spring.mail.username:}")
    private String mailUsername;

    public EmailNotifyChannel(ObjectProvider<JavaMailSender> mailSenderProvider) {
        this.mailSenderProvider = mailSenderProvider;
    }

    @PostConstruct
    void init() {
        if (mailSenderProvider.getIfAvailable() == null) {
            log.warn("[通知-EMAIL] 渠道已注册但没有可用的 JavaMailSender，请检查 spring.mail.host");
            return;
        }
        if (resolveFrom() == null) {
            // 主机配了、账号没填，是最容易忽略的中间态：能起来但发不出去
            log.warn("[通知-EMAIL] SMTP 主机已配置但缺少 spring.mail.username，"
                    + "填好邮箱和授权码后再把 EMAIL 加入 pmhub.notify.outbox.channels");
        } else {
            log.info("[通知-EMAIL] 邮件渠道已就绪，发件人 {} <{}>",
                    StringUtils.isBlank(fromName) ? "未设置显示名" : fromName, maskAddr(resolveFrom()));
        }
    }

    @Override
    public String code() {
        return CODE;
    }

    /**
     * 邮箱格式校验。
     * <p>
     * 故意不用严格的正则：RFC 允许的写法太多（带引号的本地部分、IP 字面量域名），
     * 严格正则会把合法地址误判成不可用，然后<b>永久标记跳过</b>——比发不出去更糟。
     * 这里只挡明显不是邮箱的情况（没有 @、域名没有点、超长），
     * 真伪交给 SMTP 服务器判断：它拒绝就抛异常走重试，至少还有记录。
     */
    @Override
    public boolean addressUsable(String addr) {
        if (StringUtils.isBlank(addr)) {
            return false;
        }
        String s = addr.trim();
        if (s.length() > ADDR_MAX_LEN) {
            return false;
        }
        int at = s.indexOf('@');
        if (at <= 0 || at != s.lastIndexOf('@') || at == s.length() - 1) {
            return false;
        }
        String domain = s.substring(at + 1);
        return domain.indexOf('.') > 0 && !domain.startsWith(".") && !domain.endsWith(".");
    }

    @Override
    public void send(NotifyOutbox msg) throws Exception {
        JavaMailSender sender = mailSenderProvider.getIfAvailable();
        if (sender == null) {
            // 配置问题，重试也不会好。但抛出去仍然有价值：
            // 发件箱页面能看到明确的失败原因，比静默跳过更容易排查
            throw new IllegalStateException(
                    "邮件发送器未初始化，请配置 spring.mail.host / username / password");
        }
        if (StringUtils.isBlank(msg.getReceiverAddr())) {
            throw new IllegalStateException("收件地址为空");
        }

        MimeMessage mime = sender.createMimeMessage();
        // 第二个参数 true 是 multipart，setText(plain, html) 依赖它
        MimeMessageHelper helper = new MimeMessageHelper(mime, true, "UTF-8");
        String from = resolveFrom();
        if (from == null) {
            // 没有发件人的邮件，有的服务端直接拒收、有的塞进垃圾箱，不如在这里说清楚
            throw new IllegalStateException(
                    "未配置发件人，请设置 spring.mail.username 为完整邮箱地址");
        }
        helper.setFrom(buildFrom(from));
        helper.setTo(msg.getReceiverAddr().trim());
        helper.setSubject(buildSubject(msg));
        // 纯文本在前、HTML 在后：客户端优先渲染 HTML，读不到 HTML 的退回纯文本
        helper.setText(buildPlainText(msg), buildHtml(msg));
        helper.setSentDate(new Date());

        sender.send(mime);

        log.info("[通知-EMAIL] 发送成功 id={} to={}", msg.getId(), maskAddr(msg.getReceiverAddr()));
    }

    /** 优先用显式配置的 from，否则用认证账号。两者都不是邮箱格式时返回 null，让调用方报错 */
    private String resolveFrom() {
        if (StringUtils.isNotBlank(fromOverride)) {
            return fromOverride.trim();
        }
        if (StringUtils.isNotBlank(mailUsername) && mailUsername.indexOf('@') > 0) {
            return mailUsername.trim();
        }
        return null;
    }

    /**
     * 拼 From 头，格式是 {@code 显示名 <地址>}。
     * <p>
     * <b>中文显示名必须显式指定 UTF-8。</b>
     * {@link InternetAddress#InternetAddress(String, String)} 这个双参构造按 US-ASCII 编码，
     * 传中文会抛 UnsupportedEncodingException 或编码成一串乱码（取决于实现版本）。
     * 三参构造会自动做 RFC 2047 的 base64 编码，客户端才解得回来。
     * <p>
     * 显示名里的特殊字符（逗号、引号、尖括号）由 InternetAddress 自己加引号转义，不用手拼。
     */
    private InternetAddress buildFrom(String addr) throws AddressException, UnsupportedEncodingException {
        if (StringUtils.isBlank(fromName)) {
            return new InternetAddress(addr);
        }
        return new InternetAddress(addr, fromName.trim(), "UTF-8");
    }

    private String buildSubject(NotifyOutbox msg) {
        String title = StringUtils.isBlank(msg.getTitle()) ? "通知" : msg.getTitle();
        String prefix = StringUtils.isBlank(subjectPrefix) ? "" : subjectPrefix;
        // 主题过长会被客户端截断，且部分服务端对超长 header 会拒收
        return prefix + truncate(title, 100);
    }

    /** 纯文本版：给不支持 HTML 的客户端和反垃圾网关看。结构要完整，不能只写个"请查看 HTML 版本" */
    private String buildPlainText(NotifyOutbox msg) {
        String name = StringUtils.isBlank(msg.getReceiverName()) ? "您好" : msg.getReceiverName();
        String title = StringUtils.isBlank(msg.getTitle()) ? "通知" : msg.getTitle();
        String sentAt = now();
        StringBuilder sb = new StringBuilder(360);
        sb.append(title).append('\n').append(sentAt).append("\n\n");
        sb.append(name).append("，您好：\n\n");
        sb.append(truncate(msg.getContent(), CONTENT_MAX_CHARS)).append("\n\n");

        String link = buildLink(msg);
        if (StringUtils.isNotBlank(link)) {
            sb.append("查看详情：").append(link).append("\n\n");
        }

        sb.append("此邮件由 PMHub 项目管理平台自动发送，请勿直接回复。\n");
        sb.append(footerHintOf(msg.getBizType())).append('\n');
        return sb.toString();
    }

    /**
     * HTML 版：按内部 OA 通知邮件的克制样式输出。
     * <p>
     * 全部用内联样式且只用 table 布局：邮件客户端会剥离 {@code <style>} 标签和外部 CSS，
     * 部分客户端也不支持 flex，直接写 div 布局容易错位。
     * 宽度固定 600px，顶部用细分隔线区分品牌栏、正文和页脚，不用大色块和装饰性标签。
     */
    private String buildHtml(NotifyOutbox msg) {
        String name = StringUtils.isBlank(msg.getReceiverName()) ? "您好" : msg.getReceiverName();
        String title = StringUtils.isBlank(msg.getTitle()) ? "通知" : msg.getTitle();
        String sentAt = now();
        String contentHtml = escapeHtml(truncate(msg.getContent(), CONTENT_MAX_CHARS)).replace("\n", "<br/>");
        String link = buildLink(msg);

        StringBuilder sb = new StringBuilder(1800);
        sb.append("<table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" width=\"100%\" ")
                .append("style=\"margin:0;padding:0;border-collapse:collapse;background-color:#ffffff;\">");
        sb.append("<tr><td align=\"center\" style=\"padding:0 0 8px;\">");
        sb.append("<table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" width=\"600\" ")
                .append("style=\"width:600px;max-width:600px;border-collapse:collapse;background-color:#ffffff;")
                .append("font-family:-apple-system,BlinkMacSystemFont,'Segoe UI','PingFang SC','Microsoft YaHei',sans-serif;\">");
        // 顶部品牌栏：只保留平台名称和通知类型，不用图标或彩色块
        sb.append("<tr><td style=\"padding:18px 0 14px;border-top:3px solid #2f5fb3;border-bottom:1px solid #e5e7eb;\">");
        sb.append("<table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" border=\"0\" width=\"100%\" style=\"border-collapse:collapse;\"><tr>");
        sb.append("<td style=\"font-size:14px;font-weight:700;color:#2f5fb3;line-height:20px;\">PMHub 项目管理平台</td>");
        sb.append("<td align=\"right\" style=\"font-size:12px;color:#999999;line-height:20px;\">审批通知</td>");
        sb.append("</tr></table></td></tr>");
        // 标题与通知时间
        sb.append("<tr><td style=\"padding:22px 0 4px;\">");
        sb.append("<div style=\"font-size:17px;font-weight:600;color:#222222;line-height:26px;\">")
                .append(escapeHtml(title)).append("</div>");
        sb.append("<div style=\"margin-top:8px;font-size:12px;color:#999999;line-height:20px;\">")
                .append(sentAt).append("</div>");
        sb.append("</td></tr>");
        // 称呼与正文
        sb.append("<tr><td style=\"padding:18px 0 0;font-size:14px;line-height:26px;color:#333333;\">");
        sb.append("<p style=\"margin:0 0 10px;\">").append(escapeHtml(name)).append("，您好：</p>");
        sb.append("<p style=\"margin:0;\">").append(contentHtml).append("</p>");
        sb.append("</td></tr>");
        // 详情入口：只保留一个普通链接，不重复放按钮和裸链接
        if (StringUtils.isNotBlank(link)) {
            sb.append("<tr><td style=\"padding:20px 0 22px;\"><a href=\"").append(escapeHtml(link))
                    .append("\" style=\"font-size:14px;color:#2f5fb3;line-height:22px;text-decoration:underline;\">查看详情</a></td></tr>");
        }
        // 页脚说明
        sb.append("<tr><td style=\"padding:16px 0 22px;border-top:1px solid #e5e7eb;font-size:12px;line-height:20px;color:#999999;\">")
                .append("此邮件由 PMHub 项目管理平台自动发送，请勿直接回复。<br>")
                .append(escapeHtml(footerHintOf(msg.getBizType()))).append("</td></tr>");
        sb.append("</table></td></tr></table>");
        return sb.toString();
    }

    /**
     * 按通知业务类型生成页脚提示，避免三种通知都只说“请登录系统查看”。
     *
     * @param bizType 业务类型
     * @return 页脚提示文案
     */
    private String footerHintOf(String bizType) {
        if (bizType == null) {
            return "如需查看详情，请登录系统查看。";
        }
        switch (bizType) {
            case "APPLY_TODO":
                return "如需处理审批事项，请登录系统查看。";
            case "APPLY_PASS":
                return "如需查看申报进度，请登录系统查看。";
            case "APPLY_REJECT":
                return "修改申报内容后，请重新提交审批。";
            default:
                return "如需查看详情，请登录系统查看。";
        }
    }

    private String buildLink(NotifyOutbox msg) {
        if (StringUtils.isBlank(linkTemplate) || StringUtils.isBlank(msg.getBizId())) {
            return null;
        }
        return linkTemplate.replace("{bizId}", msg.getBizId());
    }

    /**
     * HTML 转义。
     * <p>
     * 申报名称、驳回意见是用户输入，可能带 {@code <} {@code &} 这类字符。
     * 不转义轻则样式乱掉，重则邮件正文被截断（解析器认为是标签开始）。
     */
    private String escapeHtml(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }

    private String now() {
        // 每封邮件 new 一个：SimpleDateFormat 不是线程安全的，
        // 而发件箱是并发发送的，共享一个实例会偶发串日期
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date());
    }

    /** 日志里不打完整邮箱，只留前两位和域名 */
    private String maskAddr(String addr) {
        if (StringUtils.isBlank(addr)) {
            return null;
        }
        int at = addr.indexOf('@');
        if (at <= 1) {
            return "***" + (at >= 0 ? addr.substring(at) : "");
        }
        return addr.charAt(0) + "***" + addr.substring(at);
    }

    private String truncate(String s, int maxLen) {
        if (s == null) {
            return null;
        }
        return s.length() <= maxLen ? s : s.substring(0, maxLen) + "…";
    }
}
