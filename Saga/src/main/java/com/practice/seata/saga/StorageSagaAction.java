package com.practice.seata.saga;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Service("storageSagaAction")
public class StorageSagaAction {

    private static final Logger log = LoggerFactory.getLogger(StorageSagaAction.class);
    private final JdbcTemplate jdbcTemplate;
    private final Set<String> deductedOrders = ConcurrentHashMap.newKeySet();

    public StorageSagaAction(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public boolean deductStorage(String orderNo, String commodityCode, int count) {
        log.info("[Saga Forward] deductStorage orderNo={}, commodityCode={}, count={}", orderNo, commodityCode, count);
        int updated = jdbcTemplate.update(
                "UPDATE t_storage SET used = used + ?, residue = residue - ? WHERE commodity_code = ? AND residue >= ?",
                count, count, commodityCode, count
        );
        if (updated == 0) {
            throw new IllegalStateException("库存不足: " + commodityCode);
        }
        deductedOrders.add(orderNo);
        return true;
    }

    public boolean compensateStorage(String orderNo, String commodityCode, int count) {
        if (!deductedOrders.remove(orderNo)) {
            log.info("[Saga Compensate] 库存未实际扣减，跳过空补偿 orderNo={}", orderNo);
            return true;
        }
        log.warn("[Saga Compensate] compensateStorage orderNo={}, commodityCode={}, count={}", orderNo, commodityCode, count);
        jdbcTemplate.update(
                "UPDATE t_storage SET used = used - ?, residue = residue + ? WHERE commodity_code = ?",
                count, count, commodityCode
        );
        return true;
    }
}
