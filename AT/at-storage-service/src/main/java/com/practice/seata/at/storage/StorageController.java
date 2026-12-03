package com.practice.seata.at.storage;

import org.apache.seata.core.context.RootContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/storage")
public class StorageController {

    private static final Logger log = LoggerFactory.getLogger(StorageController.class);
    private final JdbcTemplate jdbcTemplate;

    public StorageController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @PostMapping("/deduct")
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> deduct(@RequestParam String commodityCode,
                                      @RequestParam int count,
                                      @RequestParam(defaultValue = "false") boolean fail,
                                      @RequestParam(defaultValue = "0") long holdMs) throws InterruptedException {
        log.info("[AT Storage] deduct start, xid={}, commodityCode={}, count={}", RootContext.getXID(), commodityCode, count);
        int updated = jdbcTemplate.update(
                "UPDATE t_storage SET used = used + ?, residue = residue - ? WHERE commodity_code = ? AND residue >= ?",
                count, count, commodityCode, count
        );
        if (updated == 0) {
            throw new IllegalStateException("库存不足或商品不存在: " + commodityCode);
        }
        if (holdMs > 0) {
            Thread.sleep(holdMs);
        }
        if (fail) {
            throw new RuntimeException("模拟库存服务异常，触发 AT 回滚");
        }
        return Map.of("status", "OK", "xid", String.valueOf(RootContext.getXID()));
    }

    @GetMapping("/get")
    public Map<String, Object> get(@RequestParam String commodityCode) {
        Map<String, Object> storage = jdbcTemplate.queryForMap(
                "SELECT commodity_code, total, used, residue FROM t_storage WHERE commodity_code = ?",
                commodityCode
        );
        Integer undoCount = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM undo_log", Integer.class);
        storage.put("undoLogCount", undoCount);
        return storage;
    }
}
