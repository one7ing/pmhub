package com.laigeoffer.pmhub.base.core.utils;

import com.github.pagehelper.PageHelper;
import com.laigeoffer.pmhub.base.core.core.page.PageDomain;
import com.laigeoffer.pmhub.base.core.core.page.TableSupport;
import com.laigeoffer.pmhub.base.core.utils.sql.SqlUtil;

/**
 * 分页工具类
 *
 * @author canghe
 */
public class PageUtils extends PageHelper {
    /**
     * 设置请求分页数据
     * <p>
     * pageNum / pageSize 走 {@link PageLimits} 压到上限内：
     * 前端一个 {@code pageSize=100000} 就能把整张表拉进内存，5 个并发直接 OOM。
     */
    public static void startPage() {
        PageDomain pageDomain = TableSupport.buildPageRequest();
        Integer pageNum = PageLimits.normalizeNum(pageDomain.getPageNum());
        Integer pageSize = PageLimits.normalizeSize(pageDomain.getPageSize());
        String orderBy = SqlUtil.escapeOrderBySql(pageDomain.getOrderBy());
        Boolean reasonable = pageDomain.getReasonable();
        PageHelper.startPage(pageNum, pageSize, orderBy).setReasonable(reasonable);
    }

    /**
     * 清理分页的线程变量
     */
    public static void clearPage() {
        PageHelper.clearPage();
    }
}
