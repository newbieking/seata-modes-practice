package com.practice.seata.saga;

import org.apache.seata.saga.engine.StateMachineEngine;
import org.apache.seata.saga.statelang.domain.StateMachineInstance;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/saga")
public class SagaController {

    private final StateMachineEngine stateMachineEngine;
    private final JdbcTemplate jdbcTemplate;

    public SagaController(StateMachineEngine stateMachineEngine, JdbcTemplate jdbcTemplate) {
        this.stateMachineEngine = stateMachineEngine;
        this.jdbcTemplate = jdbcTemplate;
    }

    @PostMapping("/order")
    public Map<String, Object> startOrder(@RequestParam(defaultValue = "USER-1") String userId,
                                          @RequestParam(defaultValue = "PRODUCT-1") String commodityCode,
                                          @RequestParam(defaultValue = "2") int count,
                                          @RequestParam(defaultValue = "100.00") BigDecimal money,
                                          @RequestParam(defaultValue = "false") boolean failAccount) {
        String orderNo = "SAGA-" + UUID.randomUUID().toString().substring(0, 8);
        Map<String, Object> params = new HashMap<>();
        params.put("orderNo", orderNo);
        params.put("userId", userId);
        params.put("commodityCode", commodityCode);
        params.put("count", count);
        params.put("money", money);
        params.put("failAccount", failAccount);

        StateMachineInstance inst = stateMachineEngine.startWithBusinessKey("orderSaga", null, orderNo, params);
        return Map.of(
                "orderNo", orderNo,
                "machineInstId", inst.getId(),
                "status", String.valueOf(inst.getStatus()),
                "compensationStatus", String.valueOf(inst.getCompensationStatus())
        );
    }

    @GetMapping("/inspect")
    public Map<String, Object> inspect() {
        List<Map<String, Object>> orders = jdbcTemplate.queryForList(
                "SELECT id, order_no, count, money, status FROM t_order ORDER BY id DESC"
        );
        Map<String, Object> storage = jdbcTemplate.queryForMap(
                "SELECT commodity_code, total, used, residue FROM t_storage WHERE commodity_code = 'PRODUCT-1'"
        );
        Map<String, Object> account = jdbcTemplate.queryForMap(
                "SELECT user_id, total, used, residue FROM t_account WHERE user_id = 'USER-1'"
        );
        List<Map<String, Object>> stateMachines = jdbcTemplate.queryForList(
                "SELECT id, business_key, status, compensation_status FROM seata_state_machine_inst ORDER BY gmt_started DESC LIMIT 5"
        );
        List<Map<String, Object>> states = jdbcTemplate.queryForList(
                "SELECT machine_inst_id, name, service_method, status, state_id_compensated_for FROM seata_state_inst ORDER BY gmt_started DESC LIMIT 15"
        );
        return Map.of(
                "orders", orders,
                "storage", storage,
                "account", account,
                "stateMachines", stateMachines,
                "states", states
        );
    }
}
