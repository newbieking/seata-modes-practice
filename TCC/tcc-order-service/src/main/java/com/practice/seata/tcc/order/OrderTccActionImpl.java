package com.practice.seata.tcc.order;

import org.apache.seata.rm.tcc.api.BusinessActionContext;
import org.apache.seata.rm.tcc.api.BusinessActionContextParameter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
public class OrderTccActionImpl implements OrderTccAction {

    private static final Logger log = LoggerFactory.getLogger(OrderTccActionImpl.class);
    private static final int FENCE_TRIED = 1;
    private static final int FENCE_COMMITTED = 2;
    private static final int FENCE_ROLLBACKED = 3;
    private static final int FENCE_SUSPENDED = 4;

    private final JdbcTemplate jdbcTemplate;

    public OrderTccActionImpl(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean tryCreate(BusinessActionContext ctx,
                             @BusinessActionContextParameter(paramName = "orderNo") String orderNo,
                             @BusinessActionContextParameter(paramName = "userId") String userId,
                             @BusinessActionContextParameter(paramName = "commodityCode") String commodityCode,
                             @BusinessActionContextParameter(paramName = "count") int count,
                             @BusinessActionContextParameter(paramName = "money") BigDecimal money) {
        String xid = ctx.getXid();
        long branchId = ctx.getBranchId();
        log.info("[TCC Order Try] xid={}, branchId={}, orderNo={}", xid, branchId, orderNo);

        try {
            jdbcTemplate.update(
                    "INSERT INTO t_tcc_fence (xid, branch_id, action_name, status, gmt_create, gmt_modified) VALUES (?, ?, ?, ?, NOW(), NOW())",
                    xid, branchId, "createOrderTcc", FENCE_TRIED
            );
        } catch (DuplicateKeyException e) {
            throw new IllegalStateException("防悬挂拦截：Order Cancel 已先到达或重复 Try");
        }

        jdbcTemplate.update(
                "INSERT INTO t_order (order_no, user_id, commodity_code, count, money, status) VALUES (?, ?, ?, ?, ?, 0)",
                orderNo, userId, commodityCode, count, money
        );
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean commit(BusinessActionContext ctx) {
        String xid = ctx.getXid();
        long branchId = ctx.getBranchId();
        String orderNo = String.valueOf(ctx.getActionContext("orderNo"));

        List<Integer> statuses = jdbcTemplate.queryForList(
                "SELECT status FROM t_tcc_fence WHERE xid = ? AND branch_id = ? FOR UPDATE",
                Integer.class, xid, branchId
        );
        if (statuses.isEmpty() || statuses.get(0) == FENCE_COMMITTED) {
            return true;
        }
        jdbcTemplate.update("UPDATE t_tcc_fence SET status = ?, gmt_modified = NOW() WHERE xid = ? AND branch_id = ?",
                FENCE_COMMITTED, xid, branchId);
        jdbcTemplate.update("UPDATE t_order SET status = 1 WHERE order_no = ?", orderNo);
        log.info("[TCC Order Confirm] 订单确认 orderNo={}", orderNo);
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean cancel(BusinessActionContext ctx) {
        String xid = ctx.getXid();
        long branchId = ctx.getBranchId();
        String orderNo = String.valueOf(ctx.getActionContext("orderNo"));

        List<Integer> statuses = jdbcTemplate.queryForList(
                "SELECT status FROM t_tcc_fence WHERE xid = ? AND branch_id = ? FOR UPDATE",
                Integer.class, xid, branchId
        );
        if (statuses.isEmpty()) {
            jdbcTemplate.update(
                    "INSERT INTO t_tcc_fence (xid, branch_id, action_name, status, gmt_create, gmt_modified) VALUES (?, ?, ?, ?, NOW(), NOW())",
                    xid, branchId, "createOrderTcc", FENCE_SUSPENDED
            );
            return true;
        }
        int status = statuses.get(0);
        if (status == FENCE_ROLLBACKED || status == FENCE_SUSPENDED) {
            return true;
        }
        jdbcTemplate.update("UPDATE t_tcc_fence SET status = ?, gmt_modified = NOW() WHERE xid = ? AND branch_id = ?",
                FENCE_ROLLBACKED, xid, branchId);
        jdbcTemplate.update("UPDATE t_order SET status = 2 WHERE order_no = ?", orderNo);
        log.info("[TCC Order Cancel] 订单取消 orderNo={}", orderNo);
        return true;
    }
}
