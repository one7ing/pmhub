package com.laigeoffer.pmhub.project.domain.dto;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 登记支出入参。
 * <p>
 * amount 用 BigDecimal，不用 double/float——金额精度不能靠运气。
 *
 * @author pmhub
 */
@Data
public class ExpenseSaveDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String projectId;

    /** EQUIPMENT/MATERIAL/TEST/TRAVEL/OTHER */
    private String itemCode;

    private BigDecimal amount;

    /** yyyy-MM-dd */
    private String expenseDate;

    private String remark;
}
