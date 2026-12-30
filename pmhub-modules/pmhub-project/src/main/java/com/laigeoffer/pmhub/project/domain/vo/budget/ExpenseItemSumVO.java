package com.laigeoffer.pmhub.project.domain.vo.budget;

import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * 按科目汇总的支出。
 *
 * @author pmhub
 */
@Data
public class ExpenseItemSumVO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String itemCode;

    private String itemName;

    private BigDecimal amount;
}
