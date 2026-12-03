package com.practice.seata.saga;

import org.apache.seata.saga.engine.StateMachineEngine;
import org.apache.seata.saga.engine.config.DbStateMachineConfig;
import org.apache.seata.saga.engine.impl.ProcessCtrlStateMachineEngine;
import org.apache.seata.saga.rm.StateMachineEngineHolder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;

@Configuration
public class SagaConfig {

    @Bean
    public DbStateMachineConfig dbStateMachineConfig(DataSource dataSource) {
        DbStateMachineConfig config = new DbStateMachineConfig();
        config.setDataSource(dataSource);
        config.setResources(new String[]{"classpath*:statelang/*.json"});
        config.setEnableAsync(false);
        config.setApplicationId("saga-order-service");
        config.setTxServiceGroup("default_tx_group");
        return config;
    }

    @Bean
    public StateMachineEngine stateMachineEngine(DbStateMachineConfig dbStateMachineConfig) {
        ProcessCtrlStateMachineEngine engine = new ProcessCtrlStateMachineEngine();
        engine.setStateMachineConfig(dbStateMachineConfig);
        StateMachineEngineHolder.setStateMachineEngine(engine);
        return engine;
    }
}
