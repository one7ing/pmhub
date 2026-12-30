package com.laigeoffer.pmhub.workflow.apply.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.laigeoffer.pmhub.base.core.mapper.BaseMapperPlus;
import com.laigeoffer.pmhub.workflow.apply.domain.ProjectApply;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.ApplyQueryDTO;
import com.laigeoffer.pmhub.workflow.apply.domain.dto.ApplyScope;
import com.laigeoffer.pmhub.workflow.apply.domain.vo.ApplyVO;
import com.laigeoffer.pmhub.workflow.apply.domain.vo.CountItemVO;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 申报单 Mapper。
 * <p>
 * 除了常规 CRUD，只有两个自定义方法是有讲究的：
 * {@link #advance} 用 version 做乐观锁，
 * {@link #bindProject} 在立项通过后回填正式项目 id。
 *
 * @author pmhub
 */
public interface ProjectApplyMapper extends BaseMapperPlus<ProjectApplyMapper, ProjectApply, ApplyVO> {

    /**
     * 分页查申报单，数据范围由 scope 决定。
     * 关联 node 表只为取"当前审批人姓名"，避免列表页每行再查一次。
     *
     * @param todoUserId 传了就是查这个人的待办（只返回卡在他手上的），不传就是查列表
     */
    IPage<ApplyVO> selectApplyPage(IPage<ApplyVO> page,
                                   @Param("query") ApplyQueryDTO query,
                                   @Param("scope") ApplyScope scope,
                                   @Param("todoUserId") Long todoUserId);

    /**
     * 按 id 查单条详情，同样带当前审批人姓名。
     */
    ApplyVO selectApplyDetail(@Param("id") String id);

    /**
     * 锁定申报单主表行（SELECT ... FOR UPDATE）。
     * <p>
     * 提交、通过、驳回、撤回四个写操作都先锁这一行，同一张单据的并发写请求
     * 在数据库层串行化；之后读快照、条件更新和推进主表都在同一事务内完成。
     *
     * @param id 申报单 id
     * @return 申报单，不存在返回 null
     */
    ProjectApply selectByIdForUpdate(@Param("id") String id);

    /**
     * 推进状态（乐观锁）。
     * <p>
     * where 条件里带 version，两个人同时点通过时只有一个能改成功，
     * 另一个影响行数为 0，Service 里据此报「操作冲突」。
     * <p>
     * currentNode / currentApproverId 不写 if：这两个字段传 null 是有意义的
     * （驳回、撤回要把"卡在谁那儿"清空），跳过不写会留下脏的待办。
     * 反过来 lastComment / finishedTime 传 null 表示"这次不改"，所以用 if 包住。
     *
     * @return 影响行数，0 表示被别人抢先改了
     */
    int advance(@Param("id") String id,
                @Param("version") Integer version,
                @Param("status") String status,
                @Param("currentNode") String currentNode,
                @Param("currentApproverId") Long currentApproverId,
                @Param("lastComment") String lastComment,
                @Param("finishedTime") java.util.Date finishedTime,
                @Param("round") Integer round,
                @Param("submittedTime") java.util.Date submittedTime);

    /**
     * 回填展示用项目 id：仅在 project_id 为空时写入，幂等且不参与补偿判断。
     *
     * @param id        申报单 id
     * @param projectId 项目 id
     * @return 影响行数
     */
    int bindProjectIfAbsent(@Param("id") String id, @Param("projectId") String projectId);

    /**
     * 取当天最大申报编号，用于生成流水号。
     */
    String selectMaxApplyNoOfDay(@Param("prefix") String prefix);

    // ==================================================================
    // 首页工作台统计
    // ==================================================================

    /**
     * 按状态分组统计，饼图用。
     * <p>
     * 用 group by 让数据库一次算完，不要在 Service 里把整个列表拉出来数——
     * 单子多了那就是全表扫描进内存。
     */
    List<CountItemVO> countGroupByStatus(@Param("scope") ApplyScope scope);

    /** 范围内申报单的申请经费合计，首页 KPI 用 */
    java.math.BigDecimal sumBudget(@Param("scope") ApplyScope scope);

    /**
     * 按提交月份分组统计，折线/柱状图用。
     *
     * @param months 往回看几个月
     */
    List<CountItemVO> countGroupByMonth(@Param("scope") ApplyScope scope, @Param("months") int months);
}
