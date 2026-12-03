-- Seata 四大分布式事务模式（AT / TCC / Saga / XA）实践初始化脚本
-- 适用环境：MySQL 8.0+

-- 1. 独立 Seata Server (TC) 存储库
CREATE DATABASE IF NOT EXISTS seata_practice DEFAULT CHARACTER SET utf8mb4;
USE seata_practice;

CREATE TABLE IF NOT EXISTS global_table (
  xid varchar(128) NOT NULL,
  transaction_id bigint DEFAULT NULL,
  status tinyint NOT NULL,
  application_id varchar(32) DEFAULT NULL,
  transaction_service_group varchar(32) DEFAULT NULL,
  transaction_name varchar(128) DEFAULT NULL,
  timeout int DEFAULT NULL,
  begin_time bigint DEFAULT NULL,
  application_data varchar(2000) DEFAULT NULL,
  gmt_create datetime DEFAULT NULL,
  gmt_modified datetime DEFAULT NULL,
  PRIMARY KEY (xid),
  KEY idx_status_gmt_modified (status, gmt_modified),
  KEY idx_transaction_id (transaction_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS branch_table (
  branch_id bigint NOT NULL,
  xid varchar(128) NOT NULL,
  transaction_id bigint DEFAULT NULL,
  resource_group_id varchar(32) DEFAULT NULL,
  resource_id varchar(256) DEFAULT NULL,
  branch_type varchar(8) DEFAULT NULL,
  status tinyint DEFAULT NULL,
  client_id varchar(64) DEFAULT NULL,
  application_data varchar(2000) DEFAULT NULL,
  gmt_create datetime DEFAULT NULL,
  gmt_modified datetime DEFAULT NULL,
  PRIMARY KEY (branch_id),
  KEY idx_xid (xid)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS lock_table (
  row_key varchar(128) NOT NULL,
  xid varchar(128) DEFAULT NULL,
  transaction_id bigint DEFAULT NULL,
  branch_id bigint NOT NULL,
  resource_id varchar(256) DEFAULT NULL,
  table_name varchar(32) DEFAULT NULL,
  pk varchar(36) DEFAULT NULL,
  status tinyint NOT NULL DEFAULT '0',
  gmt_create datetime DEFAULT NULL,
  gmt_modified datetime DEFAULT NULL,
  PRIMARY KEY (row_key),
  KEY idx_branch_id (branch_id),
  KEY idx_xid (xid),
  KEY idx_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS distributed_lock (
  lock_key CHAR(20) NOT NULL,
  lock_value VARCHAR(20) NOT NULL,
  expire BIGINT,
  PRIMARY KEY (lock_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 2. AT 模式数据库（业务表 + undo_log）
CREATE DATABASE IF NOT EXISTS seata_at_order DEFAULT CHARACTER SET utf8mb4;
USE seata_at_order;
CREATE TABLE IF NOT EXISTS t_order (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id VARCHAR(64) NOT NULL,
  commodity_code VARCHAR(64) NOT NULL,
  count INT NOT NULL,
  money DECIMAL(10,2) NOT NULL,
  status INT NOT NULL DEFAULT 1
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS undo_log (
  branch_id BIGINT NOT NULL,
  xid VARCHAR(128) NOT NULL,
  context VARCHAR(128) NOT NULL,
  rollback_info LONGBLOB NOT NULL,
  log_status INT NOT NULL,
  log_created DATETIME(6) NOT NULL,
  log_modified DATETIME(6) NOT NULL,
  UNIQUE KEY ux_undo_log (xid, branch_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE DATABASE IF NOT EXISTS seata_at_storage DEFAULT CHARACTER SET utf8mb4;
USE seata_at_storage;
CREATE TABLE IF NOT EXISTS t_storage (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  commodity_code VARCHAR(64) NOT NULL UNIQUE,
  total INT NOT NULL,
  used INT NOT NULL,
  residue INT NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
INSERT INTO t_storage (commodity_code, total, used, residue) VALUES ('PRODUCT-1', 100, 0, 100)
  ON DUPLICATE KEY UPDATE total=100, used=0, residue=100;
CREATE TABLE IF NOT EXISTS undo_log (
  branch_id BIGINT NOT NULL,
  xid VARCHAR(128) NOT NULL,
  context VARCHAR(128) NOT NULL,
  rollback_info LONGBLOB NOT NULL,
  log_status INT NOT NULL,
  log_created DATETIME(6) NOT NULL,
  log_modified DATETIME(6) NOT NULL,
  UNIQUE KEY ux_undo_log (xid, branch_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 3. TCC 模式数据库（业务冻结字段 + t_tcc_fence 幂等防悬挂表，无需 undo_log）
CREATE DATABASE IF NOT EXISTS seata_tcc_order DEFAULT CHARACTER SET utf8mb4;
USE seata_tcc_order;
CREATE TABLE IF NOT EXISTS t_order (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  order_no VARCHAR(64) NOT NULL UNIQUE,
  user_id VARCHAR(64) NOT NULL,
  commodity_code VARCHAR(64) NOT NULL,
  count INT NOT NULL,
  money DECIMAL(10,2) NOT NULL,
  status INT NOT NULL DEFAULT 0
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
CREATE TABLE IF NOT EXISTS t_tcc_fence (
  xid VARCHAR(128) NOT NULL,
  branch_id BIGINT NOT NULL,
  action_name VARCHAR(64) NOT NULL,
  status INT NOT NULL,
  gmt_create DATETIME NOT NULL,
  gmt_modified DATETIME NOT NULL,
  PRIMARY KEY (xid, branch_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE DATABASE IF NOT EXISTS seata_tcc_account DEFAULT CHARACTER SET utf8mb4;
USE seata_tcc_account;
CREATE TABLE IF NOT EXISTS t_account (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id VARCHAR(64) NOT NULL UNIQUE,
  total DECIMAL(10,2) NOT NULL,
  used DECIMAL(10,2) NOT NULL,
  frozen DECIMAL(10,2) NOT NULL,
  residue DECIMAL(10,2) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
INSERT INTO t_account (user_id, total, used, frozen, residue) VALUES ('USER-1', 1000.00, 0.00, 0.00, 1000.00)
  ON DUPLICATE KEY UPDATE total=1000.00, used=0.00, frozen=0.00, residue=1000.00;
CREATE TABLE IF NOT EXISTS t_tcc_fence (
  xid VARCHAR(128) NOT NULL,
  branch_id BIGINT NOT NULL,
  action_name VARCHAR(64) NOT NULL,
  status INT NOT NULL,
  gmt_create DATETIME NOT NULL,
  gmt_modified DATETIME NOT NULL,
  PRIMARY KEY (xid, branch_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 4. Saga 模式数据库（状态机持久化表 + 业务表）
CREATE DATABASE IF NOT EXISTS seata_saga DEFAULT CHARACTER SET utf8mb4;
USE seata_saga;
CREATE TABLE IF NOT EXISTS seata_state_machine_def (
  id VARCHAR(32) NOT NULL,
  name VARCHAR(128) NOT NULL,
  tenant_id VARCHAR(32) NOT NULL,
  app_name VARCHAR(32) NOT NULL,
  type VARCHAR(20),
  comment_ VARCHAR(255),
  ver VARCHAR(16) NOT NULL,
  gmt_create DATETIME(3) NOT NULL,
  status VARCHAR(2) NOT NULL,
  content LONGTEXT,
  recover_strategy VARCHAR(16),
  PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS seata_state_machine_inst (
  id VARCHAR(128) NOT NULL,
  machine_id VARCHAR(32) NOT NULL,
  tenant_id VARCHAR(32) NOT NULL,
  parent_id VARCHAR(128),
  gmt_started DATETIME(3) NOT NULL,
  business_key VARCHAR(48),
  start_params LONGTEXT,
  gmt_end DATETIME(3),
  excep BLOB,
  end_params LONGTEXT,
  status VARCHAR(2),
  compensation_status VARCHAR(2),
  is_running TINYINT(1),
  gmt_updated DATETIME(3) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY unikey_buz_tenant (business_key, tenant_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS seata_state_inst (
  id VARCHAR(48) NOT NULL,
  machine_inst_id VARCHAR(128) NOT NULL,
  name VARCHAR(128) NOT NULL,
  type VARCHAR(20),
  service_name VARCHAR(128),
  service_method VARCHAR(128),
  service_type VARCHAR(16),
  business_key VARCHAR(48),
  state_id_compensated_for VARCHAR(50),
  state_id_retried_for VARCHAR(50),
  gmt_started DATETIME(3) NOT NULL,
  is_for_update TINYINT(1),
  input_params LONGTEXT,
  output_params LONGTEXT,
  status VARCHAR(2) NOT NULL,
  excep BLOB,
  gmt_updated DATETIME(3),
  gmt_end DATETIME(3),
  PRIMARY KEY (id, machine_inst_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS t_order (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  order_no VARCHAR(64) NOT NULL UNIQUE,
  user_id VARCHAR(64) NOT NULL,
  commodity_code VARCHAR(64) NOT NULL,
  count INT NOT NULL,
  money DECIMAL(10,2) NOT NULL,
  status INT NOT NULL DEFAULT 1
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS t_storage (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  commodity_code VARCHAR(64) NOT NULL UNIQUE,
  total INT NOT NULL,
  used INT NOT NULL,
  residue INT NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
INSERT INTO t_storage (commodity_code, total, used, residue) VALUES ('PRODUCT-1', 100, 0, 100)
  ON DUPLICATE KEY UPDATE total=100, used=0, residue=100;

CREATE TABLE IF NOT EXISTS t_account (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id VARCHAR(64) NOT NULL UNIQUE,
  total DECIMAL(10,2) NOT NULL,
  used DECIMAL(10,2) NOT NULL,
  residue DECIMAL(10,2) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
INSERT INTO t_account (user_id, total, used, residue) VALUES ('USER-1', 1000.00, 0.00, 1000.00)
  ON DUPLICATE KEY UPDATE total=1000.00, used=0.00, residue=1000.00;

-- 5. XA 模式数据库（无需 undo_log，依赖 InnoDB 原生 XA 协议）
CREATE DATABASE IF NOT EXISTS seata_xa_order DEFAULT CHARACTER SET utf8mb4;
USE seata_xa_order;
CREATE TABLE IF NOT EXISTS t_order (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id VARCHAR(64) NOT NULL,
  commodity_code VARCHAR(64) NOT NULL,
  count INT NOT NULL,
  money DECIMAL(10,2) NOT NULL,
  status INT NOT NULL DEFAULT 1
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE DATABASE IF NOT EXISTS seata_xa_storage DEFAULT CHARACTER SET utf8mb4;
USE seata_xa_storage;
CREATE TABLE IF NOT EXISTS t_storage (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  commodity_code VARCHAR(64) NOT NULL UNIQUE,
  total INT NOT NULL,
  used INT NOT NULL,
  residue INT NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
INSERT INTO t_storage (commodity_code, total, used, residue) VALUES ('PRODUCT-1', 100, 0, 100)
  ON DUPLICATE KEY UPDATE total=100, used=0, residue=100;
