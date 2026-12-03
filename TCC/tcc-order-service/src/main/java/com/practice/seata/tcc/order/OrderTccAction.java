package com.practice.seata.tcc.order;

import org.apache.seata.rm.tcc.api.BusinessActionContext;
import org.apache.seata.rm.tcc.api.BusinessActionContextParameter;
import org.apache.seata.rm.tcc.api.LocalTCC;
import org.apache.seata.rm.tcc.api.TwoPhaseBusinessAction;

import java.math.BigDecimal;

@LocalTCC
public interface OrderTccAction {

    @TwoPhaseBusinessAction(name = "createOrderTcc", commitMethod = "commit", rollbackMethod = "cancel")
    boolean tryCreate(BusinessActionContext ctx,
                      @BusinessActionContextParameter(paramName = "orderNo") String orderNo,
                      @BusinessActionContextParameter(paramName = "userId") String userId,
                      @BusinessActionContextParameter(paramName = "commodityCode") String commodityCode,
                      @BusinessActionContextParameter(paramName = "count") int count,
                      @BusinessActionContextParameter(paramName = "money") BigDecimal money);

    boolean commit(BusinessActionContext ctx);

    boolean cancel(BusinessActionContext ctx);
}
