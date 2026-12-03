package com.practice.seata.tcc.order;

import org.apache.seata.core.context.RootContext;
import org.apache.seata.spring.annotation.GlobalTransactional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/order")
public class OrderController {

    private final OrderTccAction orderTccAction;
    private final RestTemplate restTemplate;
    private final JdbcTemplate jdbcTemplate;

    public OrderController(OrderTccAction orderTccAction, RestTemplate restTemplate, JdbcTemplate jdbcTemplate) {
        this.orderTccAction = orderTccAction;
        this.restTemplate = restTemplate;
        this.jdbcTemplate = jdbcTemplate;
    }

    @PostMapping("/create")
    @GlobalTransactional(name = "tcc-create-order", rollbackFor = Exception.class)
    public Map<String, Object> create(@RequestParam(defaultValue = "USER-1") String userId,
                                      @RequestParam(defaultValue = "PRODUCT-1") String commodityCode,
                                      @RequestParam(defaultValue = "2") int count,
                                      @RequestParam(defaultValue = "100.00") BigDecimal money,
                                      @RequestParam(defaultValue = "none") String failAt) {
        String xid = RootContext.getXID();
        String orderNo = "TCC-" + UUID.randomUUID().toString().substring(0, 8);

        orderTccAction.tryCreate(null, orderNo, userId, commodityCode, count, money);

        boolean failAccount = "inAccount".equalsIgnoreCase(failAt);
        String url = String.format("http://127.0.0.1:18201/account/deduct?userId=%s&amount=%s&fail=%s",
                userId, money, failAccount);
        restTemplate.postForObject(url, null, Map.class);

        if ("afterAccount".equalsIgnoreCase(failAt)) {
            throw new RuntimeException("模拟订单服务异常，触发 TCC Cancel 释放冻结");
        }
        return Map.of("status", "CONFIRMED", "orderNo", orderNo, "xid", String.valueOf(xid));
    }

    @GetMapping("/list")
    public List<Map<String, Object>> list() {
        return jdbcTemplate.queryForList(
                "SELECT id, order_no, user_id, commodity_code, count, money, status FROM t_order ORDER BY id DESC"
        );
    }
}
