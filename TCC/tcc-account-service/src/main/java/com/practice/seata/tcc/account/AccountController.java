package com.practice.seata.tcc.account;

import org.apache.seata.core.context.RootContext;
import org.apache.seata.rm.tcc.api.BusinessActionContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/account")
public class AccountController {

    private final AccountTccAction accountTccAction;
    private final JdbcTemplate jdbcTemplate;

    public AccountController(AccountTccAction accountTccAction, JdbcTemplate jdbcTemplate) {
        this.accountTccAction = accountTccAction;
        this.jdbcTemplate = jdbcTemplate;
    }

    @PostMapping("/deduct")
    public Map<String, Object> deduct(@RequestParam String userId,
                                      @RequestParam BigDecimal amount,
                                      @RequestParam(defaultValue = "false") boolean fail) {
        accountTccAction.tryDeduct(null, userId, amount);
        if (fail) {
            throw new RuntimeException("模拟账户服务 Try 后异常，触发 TCC 全局回滚");
        }
        return Map.of("status", "TRIED", "xid", String.valueOf(RootContext.getXID()));
    }

    /**
     * 用于直接演示 TCC 空回滚与防悬挂边界场景
     */
    @PostMapping("/fence/simulate")
    public Map<String, Object> simulateFence(@RequestParam String xid,
                                             @RequestParam long branchId,
                                             @RequestParam(defaultValue = "USER-1") String userId,
                                             @RequestParam(defaultValue = "10.00") BigDecimal amount) {
        BusinessActionContext ctx = new BusinessActionContext();
        ctx.setXid(xid);
        ctx.setBranchId(branchId);
        ctx.setActionContext(new HashMap<>(Map.of("userId", userId, "amount", amount)));

        boolean emptyRollbackOk = accountTccAction.cancel(ctx);
        String antiSuspensionResult;
        try {
            accountTccAction.tryDeduct(ctx, userId, amount);
            antiSuspensionResult = "UNEXPECTED_PASS";
        } catch (Exception ex) {
            antiSuspensionResult = ex.getMessage();
        }
        return Map.of(
                "emptyRollbackOk", emptyRollbackOk,
                "antiSuspensionBlocked", antiSuspensionResult
        );
    }

    @GetMapping("/get")
    public Map<String, Object> get(@RequestParam(defaultValue = "USER-1") String userId) {
        Map<String, Object> account = jdbcTemplate.queryForMap(
                "SELECT user_id, total, used, frozen, residue FROM t_account WHERE user_id = ?",
                userId
        );
        List<Map<String, Object>> fences = jdbcTemplate.queryForList(
                "SELECT xid, branch_id, action_name, status FROM t_tcc_fence ORDER BY gmt_create DESC LIMIT 10"
        );
        account.put("fences", fences);
        return account;
    }
}
