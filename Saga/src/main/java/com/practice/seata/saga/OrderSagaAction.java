package com.practice.seata.saga;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

@Service("orderSagaAction")
public class OrderSagaAction {

    private static final Logger log = LoggerFactory.getLogger(OrderSagaAction.class);
    private final JdbcTemplate jdbcTemplate;

    public OrderSagaAction(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public boolean createOrder(String orderNo, String userId, String commodityCode, int count, BigDecimal money) {
        log.info("[Saga Forward] createOrder orderNo={}, userId={}, money={}", orderNo, userId, money);
        jdbcTemplate.update(
                "INSERT INTO t_order (order_no, user_id, commodity_code, count, money, status) VALUES (?, ?, ?, ?, ?, 1)",
                orderNo, userId, commodityCode, count, money
        );
        return true;
    }

    public boolean compensateOrder(String orderNo) {
        log.warn("[Saga Compensate] compensateOrder orderNo={}", orderNo);
        jdbcTemplate.update("UPDATE t_order SET status = 2 WHERE order_no = ?", orderNo);
        return true;
    }
}
