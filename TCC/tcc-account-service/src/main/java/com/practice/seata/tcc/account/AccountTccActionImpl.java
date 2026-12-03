package com.practice.seata.tcc.account;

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
public class AccountTccActionImpl implements AccountTccAction {

    private static final Logger log = LoggerFactory.getLogger(AccountTccActionImpl.class);
    private static final int STATUS_TRIED = 1;
    private static final int STATUS_COMMITTED = 2;
    private static final int STATUS_ROLLBACKED = 3;
    private static final int STATUS_SUSPENDED = 4;

    private final JdbcTemplate jdbcTemplate;

    public AccountTccActionImpl(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean tryDeduct(BusinessActionContext ctx,
                             @BusinessActionContextParameter(paramName = "userId") String userId,
                             @BusinessActionContextParameter(paramName = "amount") BigDecimal amount) {
        String xid = ctx.getXid();
        long branchId = ctx.getBranchId();
        log.info("[TCC Account Try] xid={}, branchId={}, userId={}, amount={}", xid, branchId, userId, amount);

        try {
            jdbcTemplate.update(
                    "INSERT INTO t_tcc_fence (xid, branch_id, action_name, status, gmt_create, gmt_modified) VALUES (?, ?, ?, ?, NOW(), NOW())",
                    xid, branchId, "deductAccountTcc", STATUS_TRIED
            );
        } catch (DuplicateKeyException e) {
            throw new IllegalStateException("防悬挂拦截：Cancel 已先到达或重复 Try，xid=" + xid + ", branchId=" + branchId);
        }

        int updated = jdbcTemplate.update(
                "UPDATE t_account SET frozen = frozen + ?, residue = residue - ? WHERE user_id = ? AND residue >= ?",
                amount, amount, userId, amount
        );
        if (updated == 0) {
            throw new IllegalStateException("余额不足或账户不存在: " + userId);
        }
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean commit(BusinessActionContext ctx) {
        String xid = ctx.getXid();
        long branchId = ctx.getBranchId();
        String userId = String.valueOf(ctx.getActionContext("userId"));
        BigDecimal amount = new BigDecimal(String.valueOf(ctx.getActionContext("amount")));

        List<Integer> statuses = jdbcTemplate.queryForList(
                "SELECT status FROM t_tcc_fence WHERE xid = ? AND branch_id = ? FOR UPDATE",
                Integer.class, xid, branchId
        );
        if (statuses.isEmpty()) {
            log.warn("[TCC Account Confirm] 记录不存在，xid={}, branchId={}", xid, branchId);
            return false;
        }
        int status = statuses.get(0);
        if (status == STATUS_COMMITTED) {
            log.info("[TCC Account Confirm] 幂等跳过，xid={}, branchId={}", xid, branchId);
            return true;
        }
        if (status != STATUS_TRIED) {
            log.warn("[TCC Account Confirm] 状态非法 status={}, xid={}, branchId={}", status, xid, branchId);
            return false;
        }

        jdbcTemplate.update("UPDATE t_tcc_fence SET status = ?, gmt_modified = NOW() WHERE xid = ? AND branch_id = ?",
                STATUS_COMMITTED, xid, branchId);
        jdbcTemplate.update("UPDATE t_account SET frozen = frozen - ?, used = used + ? WHERE user_id = ?",
                amount, amount, userId);
        log.info("[TCC Account Confirm] 核销冻结完成 xid={}, branchId={}, amount={}", xid, branchId, amount);
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean cancel(BusinessActionContext ctx) {
        String xid = ctx.getXid();
        long branchId = ctx.getBranchId();
        String userId = String.valueOf(ctx.getActionContext("userId"));
        BigDecimal amount = new BigDecimal(String.valueOf(ctx.getActionContext("amount")));

        List<Integer> statuses = jdbcTemplate.queryForList(
                "SELECT status FROM t_tcc_fence WHERE xid = ? AND branch_id = ? FOR UPDATE",
                Integer.class, xid, branchId
        );
        if (statuses.isEmpty()) {
            // 空回滚：Try 未执行，插入 SUSPENDED 记录防止后续迟到的 Try 造成悬挂
            jdbcTemplate.update(
                    "INSERT INTO t_tcc_fence (xid, branch_id, action_name, status, gmt_create, gmt_modified) VALUES (?, ?, ?, ?, NOW(), NOW())",
                    xid, branchId, "deductAccountTcc", STATUS_SUSPENDED
            );
            log.warn("[TCC Account Cancel] 触发空回滚并写入防悬挂记录 xid={}, branchId={}", xid, branchId);
            return true;
        }
        int status = statuses.get(0);
        if (status == STATUS_ROLLBACKED || status == STATUS_SUSPENDED) {
            log.info("[TCC Account Cancel] 幂等跳过 status={}, xid={}, branchId={}", status, xid, branchId);
            return true;
        }
        if (status != STATUS_TRIED) {
            log.warn("[TCC Account Cancel] 状态非法 status={}, xid={}, branchId={}", status, xid, branchId);
            return false;
        }

        jdbcTemplate.update("UPDATE t_tcc_fence SET status = ?, gmt_modified = NOW() WHERE xid = ? AND branch_id = ?",
                STATUS_ROLLBACKED, xid, branchId);
        jdbcTemplate.update("UPDATE t_account SET frozen = frozen - ?, residue = residue + ? WHERE user_id = ?",
                amount, amount, userId);
        log.info("[TCC Account Cancel] 释放冻结完成 xid={}, branchId={}, amount={}", xid, branchId, amount);
        return true;
    }
}
