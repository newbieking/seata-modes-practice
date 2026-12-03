package com.practice.seata.xa.order;

import org.apache.seata.core.context.RootContext;
import org.apache.seata.spring.annotation.GlobalTransactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/order")
public class OrderController {

    private static final Logger log = LoggerFactory.getLogger(OrderController.class);
    private final JdbcTemplate jdbcTemplate;
    private final RestTemplate restTemplate;

    public OrderController(JdbcTemplate jdbcTemplate, RestTemplate restTemplate) {
        this.jdbcTemplate = jdbcTemplate;
        this.restTemplate = restTemplate;
    }

    @PostMapping("/create")
    @GlobalTransactional(name = "xa-create-order", rollbackFor = Exception.class)
    public Map<String, Object> create(@RequestParam(defaultValue = "USER-1") String userId,
                                      @RequestParam(defaultValue = "PRODUCT-1") String commodityCode,
                                      @RequestParam(defaultValue = "2") int count,
                                      @RequestParam(defaultValue = "100.00") BigDecimal money,
                                      @RequestParam(defaultValue = "none") String failAt,
                                      @RequestParam(defaultValue = "0") long holdMs) throws InterruptedException {
        String xid = RootContext.getXID();
        log.info("[XA Order] create start, xid={}, userId={}, count={}", xid, userId, count);

        jdbcTemplate.update(
                "INSERT INTO t_order (user_id, commodity_code, count, money, status) VALUES (?, ?, ?, ?, 1)",
                userId, commodityCode, count, money
        );

        boolean failStorage = "inStorage".equalsIgnoreCase(failAt);
        String url = String.format(
                "http://127.0.0.1:18401/storage/deduct?commodityCode=%s&count=%d&fail=%s",
                commodityCode, count, failStorage
        );
        restTemplate.postForObject(url, null, Map.class);

        if (holdMs > 0) {
            Thread.sleep(holdMs);
        }

        if ("afterStorage".equalsIgnoreCase(failAt)) {
            throw new RuntimeException("模拟订单服务二阶段前异常，触发 XA 全局回滚");
        }

        return Map.of("status", "COMMITTED", "xid", String.valueOf(xid));
    }

    @GetMapping("/list")
    public List<Map<String, Object>> list() {
        return jdbcTemplate.queryForList("SELECT id, user_id, commodity_code, count, money, status FROM t_order ORDER BY id DESC");
    }
}
