package com.laigeoffer.pmhub.project.domain.vo.budget;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Date;

/**
 * 支出记录展示对象。
 *
 * @author pmhub
 */
@Data
public class ExpenseVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String id;

    private String projectId;

    private String itemCode;

    private String itemName;

    private BigDecimal amount;

    private Date expenseDate;

    private Long handlerId;

    private String handlerName;

    private String remark;

    private Date createdTime;
}
