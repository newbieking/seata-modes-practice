# Seata 2.4.0 四大分布式事务模式实践仓库（AT / TCC / Saga / XA）

本仓库为 Seata 四大分布式事务模式的隔离实践工程，包含独立的 `seata-server` 协调器以及 **AT / TCC / Saga / XA** 四个可独立运行和 MySQL 观测的验证项目。

## 目录结构与端口规划

| 目录 | 模式 / 角色 | 服务模块与端口 | 对应 MySQL 库 |
| :--- | :--- | :--- | :--- |
| `seata-server/` | 独立 TC 协调器 | `seata-server-practice` (HTTP `17091` / TC `18091`) | `seata_practice` |
| `AT/` | AT 模式双微服务 | `at-order-service` (`18100`) + `at-storage-service` (`18101`) | `seata_at_order`, `seata_at_storage` |
| `TCC/` | TCC 模式双微服务 | `tcc-order-service` (`18200`) + `tcc-account-service` (`18201`) | `seata_tcc_order`, `seata_tcc_account` |
| `Saga/` | Saga 状态机模式 | `saga-order-service` (`18300`) | `seata_saga` |
| `XA/` | XA 模式双微服务 | `xa-order-service` (`18400`) + `xa-storage-service` (`18401`) | `seata_xa_order`, `seata_xa_storage` |

## 前置依赖

1. **JDK 17** + **Maven 3.9+**
2. **MySQL 8.0+**（默认连接 `127.0.0.1:3306`，账号 `root/root`），导入初始化脚本：
   ```bash
   mysql -u root -proot < sql/init.sql
   ```
3. **Nacos 2.x**（仅用于服务注册与发现，`127.0.0.1:8848`，默认账号 `nacos/nacos`，分组 `SEATA_PRACTICE`；所有 Seata 参数均收口在各模块 `application.yml` 中，`config.type=file`）。

## 快速启动与验证

### 1. 启动独立 Seata Server
```bash
cd seata-server
mvn spring-boot:run
```

### 2. 按模式启动并验证
- **AT 模式**（提交 / 回滚 / `lock_table` 全局锁）：
  ```bash
  cd AT/at-storage-service && mvn spring-boot:run
  cd AT/at-order-service && mvn spring-boot:run
  curl -X POST "http://127.0.0.1:18100/order/create?count=3&money=150"
  curl -X POST "http://127.0.0.1:18100/order/create?count=10&money=500&failAt=afterStorage"
  ```
- **TCC 模式**（Try-Confirm / Try-Cancel / 空回滚与防悬挂）：
  ```bash
  cd TCC/tcc-account-service && mvn spring-boot:run
  cd TCC/tcc-order-service && mvn spring-boot:run
  curl -X POST "http://127.0.0.1:18200/order/create?money=150.00"
  curl -X POST "http://127.0.0.1:18200/order/create?money=200.00&failAt=afterAccount"
  curl -X POST "http://127.0.0.1:18201/account/fence/simulate?xid=SIM-XID-001&branchId=999001"
  ```
- **Saga 模式**（正向状态机 / 反向补偿）：
  ```bash
  cd Saga && mvn spring-boot:run
  curl -X POST "http://127.0.0.1:18300/saga/order?count=3&money=120.00&failAccount=false"
  curl -X POST "http://127.0.0.1:18300/saga/order?count=5&money=200.00&failAccount=true"
  ```
- **XA 模式**（`XA RECOVER` 与 InnoDB 行锁观测）：
  ```bash
  cd XA/xa-storage-service && mvn spring-boot:run
  cd XA/xa-order-service && mvn spring-boot:run
  curl -X POST "http://127.0.0.1:18400/order/create?count=4&money=160"
  curl -X POST "http://127.0.0.1:18400/order/create?count=1&money=40&holdMs=3500"
  ```
