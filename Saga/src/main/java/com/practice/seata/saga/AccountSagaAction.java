package com.practice.seata.saga;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Service("accountSagaAction")
public class AccountSagaAction {

    private static final Logger log = LoggerFactory.getLogger(AccountSagaAction.class);
    private final JdbcTemplate jdbcTemplate;
    private final Set<String> deductedOrders = ConcurrentHashMap.newKeySet();

    public AccountSagaAction(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public boolean deductAccount(String orderNo, String userId, BigDecimal money, boolean failAccount) {
        log.info("[Saga Forward] deductAccount orderNo={}, userId={}, money={}, failAccount={}",
                orderNo, userId, money, failAccount);
        if (failAccount) {
            throw new RuntimeException("模拟账户扣款失败，触发 Saga 状态机反向补偿");
        }
        int updated = jdbcTemplate.update(
                "UPDATE t_account SET used = used + ?, residue = residue - ? WHERE user_id = ? AND residue >= ?",
                money, money, userId, money
        );
        if (updated == 0) {
            throw new IllegalStateException("账户余额不足: " + userId);
        }
        deductedOrders.add(orderNo);
        return true;
    }

    public boolean compensateAccount(String orderNo, String userId, BigDecimal money) {
        if (!deductedOrders.remove(orderNo)) {
            log.info("[Saga Compensate] 账户未实际扣款，跳过空补偿 orderNo={}", orderNo);
            return true;
        }
        log.warn("[Saga Compensate] compensateAccount orderNo={}, userId={}, money={}", orderNo, userId, money);
        jdbcTemplate.update(
                "UPDATE t_account SET used = used - ?, residue = residue + ? WHERE user_id = ?",
                money, money, userId
        );
        return true;
    }
}
