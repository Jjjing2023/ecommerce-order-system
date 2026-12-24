# 电商订单管理系统设计文档

Dec 22, 2026 · @Tianjing Liu

## 背景、目标与范围

本系统是一个分布式电商订单后端：四个独立 Spring Boot 服务通过 REST 和 Kafka 协作，保证不超卖 (No Overselling)、不重复扣款 (No Duplicate Charge)、失败订单不永久占用库存。截止日期为 2027 年 1 月 6 日 11:59 PM EST，单人完成。

**业务不变量 (Business Invariants)**，所有设计决策都围绕它们：

1. 库存永不为负，并发下单不超卖。
2. 同一笔购买最多扣款一次；重复请求、丢失响应、延迟结果都不会产生重复扣款。
3. 订单只有在库存已确认且支付成功后才能进入 COMPLETED。
4. 失败的订单最终会释放库存、撤销扣款，不留下错误的未结费用。
5. 被中断的流程可识别、可恢复，每一步都可从日志追溯。

**范围 (Scope)**：核心 100 分全部功能；改进项 (+20) 选择订单取消与退款 (Cancellation & Refund)、指标与看板 (Metrics & Dashboards)；云部署 (+30) 部署到 GCP。不做图形前端，全部流程通过 Postman 集合和自动化测试演示。

## 高层架构 (HLD)

系统由 Auth、Inventory、Order、Payment 四个独立运行的 Spring Boot 服务组成，Order 是 Saga 编排者 (Orchestrator)，Caddy 反向代理是唯一对外入口。

*Diagram: Caddy 是唯一对外入口，Order 通过 REST 与 Kafka 编排其他服务 (系统架构 · 4 个服务、1 个入口、1 个消息总线)*

Client / Postman\
Caddy 反向代理 · HTTPS 终止 · 按路径路由\
Auth · 注册 · 登录 · JWT · 收货信息加密 · auth schema\
Order · Saga 编排者 · 订单状态机 · 历史 · 支付超时 · order schema\
Inventory · 商品 · 库存 · 原子预留 · 确认与释放 · inventory schema\
Payment · 幂等扣款 · 对账 · 模拟支付网关 · payment schema\
REST\
Kafka（KRaft 模式） · payment / inventory 的 commands 与 events · key = orderId

Order 同步调用 Inventory 预留库存，其余跨服务步骤都经过 Kafka；Auth 不参与下单流程，只负责身份与个人资料。所有服务共用一个 PostgreSQL 实例，但各自只访问自己的 schema。服务之间通过 Docker Compose 内置 DNS 按服务名互相访问（如 inventory-service），不使用 Eureka。

### API 网关层 (API Gateway Layer)

Caddy 作为轻量级 API 网关 (Edge Proxy)，负责统一入口、路由和 TLS 终止；认证在各服务内部完成，因此不需要一个带业务逻辑的网关服务。API 网关是一种架构角色，可以用 Nginx、Kong、Envoy、云托管网关或 Spring Cloud Gateway 实现，本项目选择 Caddy。

| 职责 | 实现方式 |
| --- | --- |
| 统一入口 (Single Entry Point) | 对外只开放 443 端口，客户端只需一个基础地址 |
| 路由 (Routing) | 按路径前缀转发到 Docker DNS 服务名，如 `/api/orders*` → `order-service:8080` |
| TLS 终止 (TLS Termination) | 自动向 Let’s Encrypt 申请并续期证书；内部流量留在 Docker 私有网络 |
| 隐藏内部接口 | `/internal/**` 直接返回 404；数据库、Kafka、Grafana 不对外暴露 |
| 认证 (Authentication) | 不在网关做：每个服务用 Spring Security 本地验证 JWT（纵深防御，Defense in Depth） |

```
api.example.com {
    handle /api/auth/*      { reverse_proxy auth-service:8080 }
    handle /api/users/*     { reverse_proxy auth-service:8080 }
    handle /api/products*   { reverse_proxy inventory-service:8080 }
    handle /api/admin/products* { reverse_proxy inventory-service:8080 }
    handle /api/orders*     { reverse_proxy order-service:8080 }
    handle /api/admin/orders* { reverse_proxy order-service:8080 }
    handle /api/admin/payments* { reverse_proxy payment-service:8080 }
    respond /internal/* 404
}
```

选择 Caddy 而不是 Spring Cloud Gateway 的原因：JWT 校验已在各服务内完成，网关只剩路由职责；Caddy 自带自动 HTTPS，云上无需再加一层 TLS 代理；少一个 JVM 服务，节省内存，也少一份需要达到 95% 覆盖率的代码。代价是无法用 Java 编写集中式的限流 (Rate Limiting)、熔断 (Circuit Breaker) 或按用户路由逻辑；如果将来需要，可以在 Caddy 之后加入 Spring Cloud Gateway。

### 服务职责 (Service Responsibilities)

| 服务 | 负责 | 不负责 |
| --- | --- | --- |
| Auth | 注册、登录、登出、token 签发与刷新、个人资料与收货信息（加密）、管理员查看收货信息 | 订单、商品 |
| Inventory | 商品目录、价格、上下架、库存、预留的创建、确认与释放 | 订单状态、支付、超时决策 |
| Order | 下单、订单状态机、状态历史、Saga 编排、支付超时与补偿决策、取消 | 库存扣减细节、网关调用 |
| Payment | 支付记录、调用模拟网关、幂等、对账、退款、支付审计 | 订单状态 |

### 技术栈 (Tech Stack)

| 类别 | 选择 |
| --- | --- |
| 语言与框架 | Java 21、Spring Boot 4.1.4（Spring Framework 7）、Spring Web、Spring Data JPA、Spring Security |
| 消息 | Apache Kafka（KRaft 模式）、Spring for Apache Kafka |
| 存储 | PostgreSQL、Flyway |
| 安全 | JWT (RS256)、BCrypt、AES-256-GCM |
| 可观测性 | Spring Boot 内置结构化日志 (JSON)、MDC 中的 orderId 关联、Prometheus、Grafana |
| 测试 | JUnit 5、Mockito、Testcontainers、REST Assured、JaCoCo |
| 构建与运行 | Maven 多模块、Docker Compose、Caddy、GitHub Actions |

## 通信设计

需要立即反馈的操作走同步 REST，跨服务的长流程走 Kafka 异步消息。下单时库存预留是同步的，用户立刻知道有没有货；支付、确认扣减、释放、退款全部异步，任何一个服务暂时宕机都不会阻塞其他服务。

### 对外 REST 接口 (Public API)

| 服务 | 方法与路径 | 权限 | 说明 |
| --- | --- | --- | --- |
| Auth | `POST /api/auth/register` | 公开 | 注册，密码 BCrypt 哈希 |
| Auth | `POST /api/auth/login` | 公开 | 返回 Access Token 与 Refresh Token |
| Auth | `POST /api/auth/refresh` | 公开 | 用 Refresh Token 换新 Access Token |
| Auth | `POST /api/auth/logout` | 客户 | 撤销 Refresh Token；Access Token 最多 10 分钟后自然过期 |
| Auth | `GET/PUT /api/users/me` | 客户 | 查看与修改个人资料、收货信息（解密后返回） |
| Auth | `GET /api/admin/users/{id}/delivery` | 管理员 | 查看客户收货信息（解密，写审计日志），用于履约 |
| Inventory | `GET /api/products` | 公开 | 仅返回 active 商品 |
| Inventory | `POST/PUT /api/admin/products` | 管理员 | 创建、修改商品与价格 |
| Inventory | `PATCH /api/admin/products/{id}/stock` | 管理员 | 调整库存 |
| Inventory | `PATCH /api/admin/products/{id}/status` | 管理员 | 上架、下架 (deactivate) |
| Order | `POST /api/orders` | 客户 | 下单，必须带 `Idempotency-Key` header |
| Order | `GET /api/orders`、`GET /api/orders/{id}` | 客户 | 只能看自己的订单，含状态历史 |
| Order | `POST /api/orders/{id}/cancel` | 客户 | 取消订单（改进项） |
| Order | `GET /api/admin/orders` | 管理员 | 运营查询订单（不含收货信息，需要时通过 Auth 管理接口查看） |
| Payment | `GET /api/admin/payments?orderId=` | 管理员 | 支付记录审计 |

### 内部 REST 接口 (Internal API)

| 调用方 → 被调方 | 方法与路径 | 说明 |
| --- | --- | --- |
| Order → Inventory | `POST /internal/reservations` | 按 orderId 幂等预留，返回校验后的单价 |
| Payment → 模拟网关 | `POST /provider/charges`、`GET /provider/charges/{key}`、`POST /provider/refunds` | 扣款、按幂等键查询、退款 |

内部接口只在 Docker 私有网络内通过服务名直接调用，不经过 Caddy（Caddy 对 /internal/\* 返回 404）；调用时必须携带内部 API Key，详见“服务间认证”。

### Kafka Topics

命令 (Command) 与事件 (Event) 分开，所有消息的 key 都是 orderId，保证同一订单的消息落在同一分区、按顺序消费 (Partition Ordering)。

| Topic | 方向 | 消息类型 |
| --- | --- | --- |
| `payment.commands` | Order → Payment | `RequestPayment`、`RefundPayment` |
| `payment.events` | Payment → Order | `PaymentSucceeded`、`PaymentFailed`、`PaymentRefunded` |
| `inventory.commands` | Order → Inventory | `ConfirmReservation`、`ReleaseReservation` |
| `inventory.events` | Inventory → Order | `ReservationConfirmed`、`ReservationReleased` |

每个 topic 配一个死信主题 (Dead Letter Topic)，如 `payment.commands.DLT`。

### 消息信封 (Event Envelope)

```json
{
  "eventId": "uuid，消费端去重",
  "eventType": "PaymentSucceeded",
  "orderId": "uuid，同时作为消息 key",
  "occurredAt": "2026-12-28T10:15:30Z",
  "payload": { }
}
```

## 核心业务流程

成功下单经过 1 次同步 REST 调用和 4 条 Kafka 消息，最终订单 COMPLETED、支付 SUCCEEDED、预留 CONFIRMED。这正是演示 1:30–4:30 要展示的流程。

### 成功下单 (Happy Path)

1. 客户 `POST /api/orders`，带 JWT 和 `Idempotency-Key`。Order 校验身份，创建订单（CREATED）并记录历史。
2. Order 同步调用 Inventory `POST /internal/reservations`。Inventory 在一个事务里校验商品 active、原子扣减可用库存、创建预留（RESERVED），返回校验后的单价。预留没有自己的过期时间，何时释放由 Order 决定。
3. Order 用返回的单价计算总额，写入价格快照，状态改为 PAYMENT\_PENDING 并记录支付期限 `payment_deadline`，同一事务把 `RequestPayment` 写入 outbox。接口返回 202 和订单号。
4. Payment 消费 `RequestPayment`，创建支付记录并调用模拟网关扣款，成功后状态 SUCCEEDED，经 outbox 发出 `PaymentSucceeded`。
5. Order 消费 `PaymentSucceeded`，状态改为 PAID，发出 `ConfirmReservation`。
6. Inventory 消费 `ConfirmReservation`，预留改为 CONFIRMED（预留数量转为已售），发出 `ReservationConfirmed`。
7. Order 消费 `ReservationConfirmed`，状态改为 COMPLETED。客户通过 `GET /api/orders/{id}` 看到完整状态历史。

### 失败与异常流程

| 场景 | 系统行为 | 最终结果 |
| --- | --- | --- |
| 库存不足或商品已下架 | 步骤 2 事务回滚，不创建预留 | 订单 REJECTED，库存不变 |
| 支付被拒 | Payment 发 `PaymentFailed`；Order 发 `ReleaseReservation` | 订单 CANCELLED，库存恢复，无扣款 |
| 支付响应丢失或延迟 | 支付记为 UNKNOWN，对账查询网关后再发结果事件 | 按真实结果完成或取消，只扣款一次 |
| 超过支付期限仍无确定结果 | Order 超时任务把订单改为 CANCELLED，发 `ReleaseReservation` 和 `RefundPayment`；Payment 先确定原始结果，已扣款则退款，未扣款则作废，之后不再扣款 | 订单 CANCELLED，库存恢复，没有未结扣款 |
| 重复提交同一请求 | `Idempotency-Key` 唯一约束命中 | 返回已有订单，不重复下单 |
| 同一事件被投递两次 | `processed_events` 去重 | 只生效一次 |
| Kafka 暂时不可用 | 事件留在 outbox，恢复后补发 | 订单延迟完成，不丢失 |
| Payment 或 Inventory 宕机 | 消息在 Kafka 中等待；Order 恢复任务重试卡住的预留 | 服务恢复后流程自动继续 |
| Order 宕机 | 预留保持占用；Order 恢复后，超时任务和恢复任务继续推进 | 依赖恢复后流程继续，库存最终释放或售出 |
| 客户取消（改进项） | 未支付：释放预留；已完成：退款并恢复库存 | 订单 CANCELLED 或 REFUNDED |

## 状态机

订单共 8 个状态，COMPLETED、REJECTED、CANCELLED、REFUNDED 为终态。支付的“不确定”只存在于 Payment 内部，订单在对账期间一直停留在 PAYMENT\_PENDING，只有拿到确定结果才会前进。

*Diagram: 订单只有在支付成功且库存确认后才会 COMPLETED (订单状态机 · 8 个状态)*

CREATED\
PAYMENT\_PENDING\
PAID\
COMPLETED\
REJECTED\
CANCELLED\
REFUND\_PENDING\
REFUNDED\
预留成功\
支付成功\
确认成功\
库存不足 / 下架\
支付失败 / 客户取消\
超过支付期限\
客户取消\
退款完成\
灰底 = 失败或撤销的终态 · 强调 = 成功终态

每次转换都写入 `order_status_history`；不在图中的转换一律拒绝。已 CANCELLED 的订单若迟到收到 `PaymentSucceeded`，状态不变，但会发出 `RefundPayment` 撤销这笔扣款。

### 支付与库存预留的状态

| 实体 | 状态与转换 |
| --- | --- |
| 支付 (Payment) | PENDING → SUCCEEDED / FAILED / UNKNOWN；UNKNOWN 经对账 → SUCCEEDED 或 FAILED；SUCCEEDED → REFUNDED；订单已取消且确认未扣款 → VOIDED（之后不再扣款） |
| 库存预留 (Reservation) | RESERVED → CONFIRMED / RELEASED；CONFIRMED 在客户取消已完成订单时 → RELEASED（库存加回）。只有 Order 的命令能改变预留状态 |

## 数据模型

一个 PostgreSQL 实例，每个服务一个独立 schema（逻辑上的 Database per Service），服务之间不跨 schema 查询，只通过 API 和事件交互。表结构用 Flyway 管理迁移。每个服务都有 `outbox_events` 和 `processed_events` 两张基础设施表（见“并发、一致性与幂等”）。

| 表 | 服务 | 关键字段 | 关键约束 |
| --- | --- | --- | --- |
| `users` | Auth | id, email, password\_hash, role, full\_name | email 唯一；password\_hash 为 BCrypt |
| `delivery_info` | Auth | user\_id, address\_enc, phone\_enc | 地址、电话 AES-GCM 加密存储 |
| `refresh_tokens` | Auth | id, user\_id, token\_hash, expires\_at, revoked | 只存哈希，不存明文 token |
| `products` | Inventory | id, name, price, active, available\_qty, reserved\_qty, version, created\_at, updated\_at | `price`、`available_qty`、`reserved_qty` 均有 `>= 0` 的 CHECK 约束 |
| `reservations` | Inventory | id, order\_id, status, created\_at | order\_id 唯一（预留幂等） |
| `reservation_items` | Inventory | reservation\_id, product\_id, qty, unit\_price | 记录预留时校验的单价 |
| `orders` | Order | id, customer\_id, idempotency\_key, status, total\_amount, payment\_deadline, version | `(customer_id, idempotency_key)` 唯一 |
| `order_items` | Order | order\_id, product\_id, product\_name, qty, unit\_price | 下单时的价格快照，之后改价不影响 |
| `order_status_history` | Order | order\_id, from\_status, to\_status, reason, event\_id, created\_at | 只追加 (Append-only) |
| `payments` | Payment | id, order\_id, amount, status, provider\_charge\_id, attempts, version | order\_id 唯一（一单一笔支付） |
| `payment_events` | Payment | payment\_id, type, detail, created\_at | 支付审计日志 |
| `provider_charges` | 模拟网关 | idempotency\_key, amount, status, created\_at | idempotency\_key 唯一 |

金额统一用 `NUMERIC(12,2)` 和 Java `BigDecimal`，避免浮点误差。所有主键使用 UUID：各服务独立生成、无需协调，并且不可猜测，无法通过递增 ID 探测其他客户的订单。

## 并发、一致性与幂等

系统不使用分布式事务 (2PC)，而是用 Saga 编排 + 本地事务 + 幂等，换取最终一致性 (Eventual Consistency)。下面六个机制分别守住一个或多个业务不变量。

### 1. 防超卖：原子条件更新

一个订单的全部商品在 Inventory 的同一个本地事务里预留。每个商品执行：

```sql
UPDATE products
SET available_qty = available_qty - :qty,
    reserved_qty  = reserved_qty  + :qty
WHERE id = :id AND active = true AND available_qty >= :qty;
```

任何一行影响行数为 0（库存不足或已下架），整个事务回滚，订单被拒绝，实现“全部满足或全部失败”。商品按 productId 排序后依次更新，避免两个订单交叉加锁造成死锁 (Deadlock)。`available_qty >= 0` 的 CHECK 约束是最后一道防线。确认扣减时 `reserved_qty` 减少；释放时数量从 `reserved_qty` 加回 `available_qty`。

竞争失败的请求**直接拒绝而不是等待**：等待会占用数据库连接、拉长响应时间，而库存不足时等待通常也没有意义。

### 2. 下单幂等：Idempotency-Key

客户端每次“有意购买”生成一个新的 `Idempotency-Key`。订单表上 `(customer_id, idempotency_key)` 唯一约束：重传的请求命中约束，直接返回已有订单；新的购买即使商品完全相同，也因为 key 不同而成为新订单。同一个 key 搭配不同的请求内容时返回 422，防止客户端误用。

### 3. 事务性发件箱 (Transactional Outbox)

业务数据和待发事件写入同一个本地事务的 `outbox_events` 表，由定时轮询器 (Polling Publisher) 每秒读取未发送的记录发往 Kafka，收到 broker 确认 (acks=all) 后标记已发送。这样不会出现“数据库已更新但消息没发出去”或反过来的情况。Kafka 暂时不可用时，事件留在 outbox 里，恢复后自动补发。

### 4. 幂等消费者 (Idempotent Consumer)

Kafka 的投递语义是至少一次 (At-least-once)，同一条消息可能被消费多次。每个消费者在处理业务的同一个事务里向 `processed_events` 插入 eventId（主键）；插入冲突说明已处理过，直接跳过。配合 orderId 分区顺序和状态机校验，乱序或重复的事件不会产生重复效果。

### 5. 状态转换保护

订单、支付、预留的状态更新都使用乐观锁 (`@Version`) 并校验“当前状态 → 目标状态”是否合法。非法转换（例如已 CANCELLED 的订单收到 `PaymentSucceeded`）不会被执行，而是记录告警日志并进入补偿分支（见“支付处理与对账”）。

### 6. 支付超时与支付结果的竞态 (Race Condition)

Order 的超时任务和 `PaymentSucceeded` 消费者可能同时修改同一张订单。竞争无法避免，设计目标是保证只有一方生效。两个操作都使用以“当前状态为 PAYMENT\_PENDING”为条件的更新 (Compare-and-Set)：

```sql
-- 超时任务
UPDATE orders SET status = 'CANCELLED'
WHERE id = :id AND status = 'PAYMENT_PENDING' AND payment_deadline < now();

-- 支付成功消费者
UPDATE orders SET status = 'PAID'
WHERE id = :id AND status = 'PAYMENT_PENDING';
```

数据库行锁 (Row Lock) 使两条语句串行执行，后执行的一方影响行数为 0。

| 先执行的一方 | 结果 |
| --- | --- |
| 支付成功 | 订单 PAID，随后确认预留、COMPLETED；超时任务跳过 |
| 超时 | 订单 CANCELLED，释放预留并发 `RefundPayment`；随后到达的 `PaymentSucceeded` 走补偿分支，这笔扣款被退回 |

状态更新、状态历史和 outbox 事件在同一个本地事务中写入，且只在影响行数为 1 时执行。禁止“先查询状态、再在 Java 中判断并保存”的写法 (Read-then-Write)：两个线程都会读到 PAYMENT\_PENDING，导致订单既被取消又被确认，库存被释放的同时又被售出。

由于只有 Order 能决定释放，Inventory 侧的“确认”永远不会和“过期”冲突，预留状态只由 Order 的命令推进。超时是兜底而不是常态：支付期限（15 分钟）远大于网关调用超时（5 秒）加若干轮对账（每 30 秒）。

**对应测试**：用 `CountDownLatch` 让超时与支付成功同时开始并重复多次，断言最终恰好是“COMPLETED”或“CANCELLED 并且已退款”两者之一，且 `available_qty + reserved_qty + 已售数量` 始终等于初始库存。

### 失败处理与恢复

消费失败时由 Spring Kafka `DefaultErrorHandler` 指数退避重试 (Exponential Backoff)，仍失败则进入 DLT 并记录错误日志，可人工重放。每个服务有恢复任务 (Recovery Job)：Order 定期扫描停留在 CREATED 过久的订单并重试预留（预留按 orderId 幂等，可安全重试）；Order 定期把超过支付期限的订单改为 CANCELLED 并发出补偿命令；Payment 定期对账 UNKNOWN 支付。服务重启后，这些任务会自动推进被中断的流程。

## 支付处理与对账

核心原则是**先查询，后重试**：只要支付结果不确定，系统就绝不发起新的扣款，而是先向网关查询原始结果。orderId 同时是支付记录的唯一键和发给网关的幂等键，所以同一订单在任何情况下最多只会被扣款一次。

### 模拟支付网关 (Mock Payment Provider)

网关作为 Payment 服务里的独立模块，通过 HTTP 调用，行为由请求里的测试支付令牌 (Test Payment Token) 控制，不涉及真实卡信息：

| 令牌 | 行为 | 用于验证 |
| --- | --- | --- |
| `tok_success` | 立即成功 | 正常下单 |
| `tok_decline` | 立即拒绝 | 支付失败、释放库存 |
| `tok_timeout` | 扣款成功，但响应超时丢失 | 响应丢失后不重复扣款 |
| `tok_delayed` | 先返回 PENDING，稍后可查询到最终结果 | 延迟结果对账 |

网关按幂等键存储每笔扣款：用同一个 key 重复请求，返回原结果而不会再扣一次；`GET /provider/charges/{key}` 可查询任意一笔的真实状态；`POST /provider/refunds` 支持冲正退款 (Reversal)。

### 处理流程

1. 消费 `RequestPayment`：按 orderId 查找或创建支付记录（唯一约束保证只有一条），状态 PENDING。已经是终态的记录直接重发对应结果事件，不再调用网关。
2. 调用网关扣款，金额取自命令中的订单总额，并与订单金额校验一致。
3. 成功 → SUCCEEDED，发 `PaymentSucceeded`；拒绝 → FAILED，发 `PaymentFailed`；超时、连接中断、返回 PENDING → UNKNOWN，不发任何结果事件。
4. 对账任务 (Reconciliation Job) 每 30 秒扫描 UNKNOWN 记录，用幂等键查询网关，得到确定结果后再更新状态并发事件。查询多次仍失败（网关宕机）就继续保持 UNKNOWN，网关恢复后自动解决。

每次状态变化都写入 `payment_events` 审计表，记录调用、响应、重试次数和对账结果。

### 退款与补偿 (Compensation)

冲正 (Reversal) 是课程对模拟支付网关的核心要求。以下情况会触发 `RefundPayment`，Payment 按 orderId 幂等处理：

- 订单因超过支付期限被取消。Payment 先确定这笔支付的原始结果：已扣款则退款并发出 `PaymentRefunded`；尚未扣款则把记录改为 VOIDED，之后收到的 `RequestPayment` 不再扣款。
- 订单已被取消或已失败，迟到的 `PaymentSucceeded` 才到达（非法状态转换）。
- 客户取消一个已完成的订单（改进项，同时把库存加回）。

退款也遵循“先查询后重试”：退款结果不确定时同样进入对账，不会重复退款。

## 认证、授权与数据安全

### 认证与会话设计 (Authentication & Session)

Auth 用 RS256 私钥签发 JWT，其他服务只持有公钥，在本地用 Spring Security Resource Server 验签，不需要每次回调 Auth。

| Token | 有效期 | 存放 | 失效方式 |
| --- | --- | --- | --- |
| Access Token (JWT) | 10 分钟 | 客户端 | 过期 |
| Refresh Token | 7 天 | 数据库只存哈希 | 登出或刷新时撤销，刷新时轮换 (Rotation) |

**会话设计 (Session Design)**：课程要求“登出按所选会话设计终止访问”。我们选择“短期 Access Token + 可撤销的 Refresh Token”：登出时在数据库中撤销 Refresh Token，之后无法再换取新的 Access Token；已签发的 Access Token 最多 10 分钟后自然过期。签名被篡改、过期或格式错误的 token 一律返回 401；已撤销的 Refresh Token 无法刷新。

四个服务通过同一个共享安全模块 (Shared Security Module) 用公钥验签，完全无状态。不引入 Redis 黑名单的理由：它只能把登出生效时间从“最多 10 分钟”缩短到“立即”，却要多一个基础设施容器、一个每次请求都要访问的依赖，以及相应的测试；在 >95% 覆盖率的约束下，这个收益不值得。

### 授权 (Authorization)

两种角色：CUSTOMER 和 ADMIN，写在 JWT 的 `role` claim 中，用 `@PreAuthorize` 做方法级控制。资源归属校验在业务层：订单查询总是带上 `customer_id = 当前用户` 条件，访问他人订单返回 404（不暴露资源是否存在）。客户调用管理员接口返回 403。内部接口 (`/internal/**`) 只接受内部 API Key，不接受用户 token。

### 服务间认证 (Service-to-Service Authentication)

唯一的内部 REST 调用是 Order → Inventory 预留库存。内部接口用预共享密钥 (Pre-shared Key) 保护：

1. 密钥通过环境变量 `INTERNAL_API_KEY` 注入调用方和被调用方，不进入仓库。
2. 调用时放在 `X-Internal-Api-Key` header 中；被调用方用常量时间比较 (Constant-time Comparison) 校验，失败返回 401。`/internal/**` 不接受用户 token。
3. 用户 JWT 不会被转发到内部接口：用户身份已由入口服务验证，通过请求体中的 `customerId` 传递。

三层隔离共同保护内部接口：网络上只在 Docker 私有网络可达；路由上 Caddy 不转发 `/internal/*`；应用上必须持有内部 API Key。Kafka 消息不携带凭证，其可信度依赖网络隔离：Kafka 端口不对外开放，只有本系统的服务能生产和消费消息。

### 数据保护 (Data Protection)

- **密码**：BCrypt 哈希（cost 12），从不明文存储或返回。
- **收货地址与电话**：AES-256-GCM 字段级加密 (Field-Level Encryption)，通过 JPA `AttributeConverter` 透明加解密，每次加密使用随机 IV。只有本人查看资料、管理员通过 Auth 管理接口查看这两个授权操作会解密，管理员每次查看都写审计日志。
- **密钥管理**：JWT 私钥、AES 密钥、内部 API Key、数据库密码全部通过环境变量注入，仓库只提交 `.env.example`；`.gitignore` 排除 `.env` 和密钥文件。云上使用 GCP Secret Manager（可选）。
- **传输加密**：对外流量由 Caddy 终止 HTTPS (TLS)；内部服务、Kafka、数据库只在 Docker 内部网络通信，不对公网开放端口。
- **日志脱敏 (Log Masking)**：日志只记录 ID 和状态，不记录密码、token、地址、电话；Logback 配置脱敏规则作为兜底，并用测试验证日志中不出现敏感字段。

## 可观测性：日志、追踪、指标

一笔订单从 HTTP 请求到最后一个 Kafka 事件，每条日志都带同一个 orderId（所有 Kafka 消息的 key 本来就是 orderId），按 orderId 检索就能看到这笔订单在三个服务里的完整链路。这也是演示最后 90 秒“查看相关日志”的方式。

### 结构化日志与追踪 (Structured Logging & Tracing)

- 用 Spring Boot 内置的结构化日志 (`logging.structured.format.console`) 输出 JSON，不需要额外依赖。
- HTTP 请求进入时和 Kafka 消费者处理消息时，把 orderId 和 eventType 放入 MDC，每行日志都包含 `service`、`orderId`、`eventType`。
- Micrometer 的 traceId 跨 Kafka 传播作为可选项，时间富余时再做。
- 必须记录的事件：状态转换（旧状态、新状态、原因）、发出与消费的每条消息、网关调用与响应、重试、对账结果、进入 DLT 的消息、认证失败。
- 级别约定：业务状态变化用 INFO，可恢复的异常（重试、UNKNOWN）用 WARN，需要人工处理的（DLT、对账长期未解决）用 ERROR。

### 指标与看板 (Metrics & Dashboards，改进项)

Spring Boot Actuator + Micrometer 暴露 Prometheus 指标，Grafana 预置一个看板，配置文件随仓库提交（Provisioning as Code）。

| 指标 | 类型 | 用途 |
| --- | --- | --- |
| `orders_created_total`、`orders_completed_total`、`orders_failed_total{reason}` | Counter | 订单成功率与失败原因 |
| `payments_total{result}` | Counter | 成功、拒绝、未知的比例 |
| `payments_unknown_current` | Gauge | 待对账数量 |
| `reservations_active` | Gauge | 当前占用的预留数 |
| `outbox_pending_events` | Gauge | 消息积压，反映 Kafka 是否可用 |
| HTTP 延迟、Kafka consumer lag、JVM | 内置 | 性能与健康 |

告警规则 (Alerting，可选)：UNKNOWN 支付持续超过 5 分钟、outbox 积压持续增长、DLT 出现新消息。

## 测试策略与覆盖率

演示只展示成功路径，失败恢复、并发、安全全部由自动化测试证明，因此每个验收场景 (Acceptance Scenario) 都对应至少一个测试。覆盖率要求：应用代码聚合行覆盖率 (Aggregate Line Coverage) 大于 95%。

### 测试分层

| 层次 | 工具 | 覆盖内容 |
| --- | --- | --- |
| 单元测试 (Unit) | JUnit 5、Mockito、AssertJ | 状态机转换、金额计算、加解密、token 校验 |
| 切片测试 (Slice) | `@WebMvcTest`、`@DataJpaTest` | 控制器权限、参数校验、Repository 查询与约束 |
| 集成测试 (Integration) | `@SpringBootTest` + Testcontainers（PostgreSQL、Kafka） | 真实数据库并发、outbox 发布、消费者幂等、DLT |
| 端到端演示 (End-to-End) | Postman 集合 + `docker compose` | 完整下单流程，用于演示；不计入覆盖率 |

### 验收场景与对应测试

| 验收场景 | 测试做法 |
| --- | --- |
| 注册与认证 | 注册、登录、访问受保护接口成功 |
| 无效或过期凭证、越权访问 | 篡改签名、过期 token、登出后 Refresh Token 无法刷新、访问他人订单、客户调用管理接口 |
| 授权访问收货信息 | 数据库中为密文，授权接口返回明文，日志中无明文 |
| 管理员更新商品 | 改价、下架后查询结果正确，已有订单价格不变 |
| 多商品成功下单 | 订单 COMPLETED、支付金额等于订单总额、库存正确扣减 |
| 库存不足或商品下架 | 订单 REJECTED，库存不变 |
| 支付被拒 | 订单 CANCELLED，库存回到原值，无扣款记录 |
| 并发抢购有限库存 | `ExecutorService` + `CountDownLatch` 同时发起 N 个请求，成功数等于可售数量，库存不为负 |
| 重复提交、重复事件 | 同一 Idempotency-Key 重发返回同一订单；同一事件投递两次只生效一次 |
| 支付结果延迟或丢失 | `tok_timeout` 与 `tok_delayed`：对账后订单正确，网关只有一笔扣款 |
| 服务临时宕机 | 集成测试中暂停 Kafka 容器：事件留在 outbox，恢复后补发；超时任务把卡住的订单取消并补偿 |

### 覆盖率配置

JaCoCo 插件在父 POM 中统一配置：每个模块运行测试时挂载 JaCoCo agent 收集覆盖率，并生成本模块的报告。聚合报告由一个专门的 `coverage-report` 模块生成：它依赖所有服务模块、在 Reactor 中最后构建，执行 `report-aggregate`，生成的 HTML 报告作为提交证据。`report-aggregate` 不能放在父 POM 里，因为 Reactor 最先构建父 POM，那时还没有可聚合的数据。

**覆盖率门槛只检查聚合结果**，与课程要求完全一致：聚合行覆盖率必须严格大于 95%。JaCoCo 自带的 `check` 只能检查当前模块自己的类，不支持对聚合报告设置门槛，所以由一个小脚本读取聚合报告的 `jacoco.csv`，累加所有类的已覆盖行数和未覆盖行数，比例不大于 95% 时返回失败；CI 在构建之后运行这个脚本。放弃的替代方案是“每个模块各自达到 96%”：它能用 JaCoCo 内置功能实现，但比课程要求更严格，不允许用覆盖率高的模块弥补覆盖率低的模块。代价是门槛只在构建最后检查一次，单个模块的覆盖率下降要看报告才能发现。

覆盖率只统计在测试 JVM 中运行的代码，所以覆盖率来自各服务内部的单元、切片和集成测试；在其他容器中运行的端到端流程不计入。

排除项及理由（写入 README）：只有 `main` 方法的 `*Application` 启动类（没有业务逻辑，由集成测试间接启动）；只有字段的配置属性类 (`@ConfigurationProperties`)；生成代码。从第一天起在 CI（GitHub Actions）中运行，覆盖率报告随提交保存。

## 部署：本地与 GCP

本地和云上使用同一份 `docker-compose.yml`，差别只在环境变量和 Caddy 的域名配置，保证“本地能跑”就等于“云上能跑”。

### 本地运行 (Local)

`docker compose up` 启动 PostgreSQL、Kafka（KRaft 模式，无需 ZooKeeper）、四个服务、Caddy、Prometheus、Grafana。服务启动时由 Flyway 建表，一个 seed 脚本创建管理员账号和演示商品。README 写明 JDK 版本、构建命令、`.env` 配置方法和 Postman 集合的使用顺序。

### GCP 部署 (Cloud Deployment)

| 项目 | 选择 | 说明 |
| --- | --- | --- |
| 计算 | Compute Engine `e2-standard-2`（2 vCPU / 8 GB） | Kafka + 4 个 JVM 服务，4 GB 内存不够 |
| 网络 | 静态外部 IP；防火墙只开放 80/443 | SSH 走 IAP 或限定来源 IP |
| HTTPS | Caddy 自动申请 Let’s Encrypt 证书 | 需要一个域名（便宜域名或 sslip.io） |
| 持久化 | Persistent Disk 挂载 Docker volumes | 配置快照计划 (Snapshot Schedule) 作为备份 |
| 密钥 | VM 上的 `.env`（不进 Git），可选 Secret Manager |  |
| 监控 | Prometheus + Grafana（不对公网开放，通过 SSH 隧道访问），可选 Ops Agent | 与改进项的指标看板共用 |
| 成本控制 | Billing 预算提醒；开发间隙停机 | 使用 300 美元试用额度 |

部署文档包含：从零创建 VM 的步骤、安装 Docker、拉取代码、配置 `.env`、启动、验证（健康检查与一次完整下单），以及备份与恢复方法。可选升级：PostgreSQL 换成 Cloud SQL，时间富余时再做。

## 关键决策与取舍

演示的前 90 秒重点讲前两项：Saga + Outbox 保证跨服务一致性，以及“先查询后重试”的支付对账。

| 决策 | 选择 | 放弃的方案 | 理由与代价 |
| --- | --- | --- | --- |
| 跨服务一致性 | 编排式 Saga (Orchestration) + Transactional Outbox | 2PC；协同式 Saga (Choreography) | 流程集中在 Order，状态清晰易测试；代价是 Order 逻辑较重 |
| 不确定的支付结果 | 记为 UNKNOWN，对账后才前进 | 超时直接重试扣款 | 绝不重复扣款；代价是订单可能短暂停留在 PAYMENT\_PENDING |
| 防超卖 | 原子条件 UPDATE，冲突即拒绝 | 悲观锁等待；缓存中扣减 | 简单、由数据库保证正确；高并发下部分请求被拒 |
| 库存预留时机 | 同步 REST 预留 | 全部异步 | 用户立即知道有没有货；Inventory 宕机时无法下单 |
| 消息语义 | 至少一次 + 幂等消费者 | 依赖 Kafka 事务的恰好一次 | 跨数据库与 Kafka 时更可靠，易于测试 |
| 登出（会话设计） | 10 分钟 Access Token + 数据库中可撤销的 Refresh Token | Redis jti 黑名单；服务端 Session | 课程允许按所选会话设计终止访问；无状态、少一个基础设施依赖。代价是登出后已签发的 Access Token 最多 10 分钟内仍有效 |
| 数据库 | 单个 PostgreSQL 实例，每服务独立 schema | 每服务独立实例 | 节省本地与云上资源，逻辑隔离仍然保持 |
| 服务数量 | 4 个业务服务 + Caddy 作为轻量 API 网关 | 更细的拆分；用 Spring Cloud Gateway 实现网关 | 认证已在各服务内完成，网关只需路由与 TLS；少一个 Java 服务，有利于 95% 覆盖率。代价是没有集中式限流与熔断 |
| 服务发现 (Service Discovery) | Docker Compose 内置 DNS，按服务名访问 | Eureka + Spring Cloud LoadBalancer | 每个服务单实例、地址固定，DNS 足够；少一个进程和一套客户端配置。代价是不支持动态扩容与客户端负载均衡 |
| 服务间认证 | 预共享内部 API Key + 网络隔离 + Caddy 拦截 | 服务 JWT（Client Credentials） | 只有一条内部调用（Order → Inventory），API Key 代码量最小；代价是无法区分调用方，并且密钥需要手动轮换 |
| 支付超时归属 | Order（编排者）统一判断支付期限并发出补偿命令 | Inventory 让预留自行过期 | 只有一个决策者，竞态收敛到 Order 的同一行数据上，用条件更新即可解决；代价是 Order 宕机期间库存保持占用，直到 Order 恢复（课程允许“依赖恢复后可恢复”） |
| 管理员查看收货信息 | Auth 提供管理接口 | Order 内部调用 Auth 获取 | 少一条服务间调用和一种失败场景，解密只发生在 Auth 内部 |
| 日志关联 | MDC 中的 orderId + Spring Boot 内置 JSON 日志 | Micrometer traceId 跨 Kafka 传播 | orderId 本来就是所有消息的 key，按业务 ID 检索更直观；代价是无法关联与订单无关的请求 |
| 覆盖率与端到端测试 | 服务内集成测试 + 专门的聚合模块；端到端只用于演示 | Testcontainers 启动四个服务的端到端测试 | JaCoCo 只统计测试 JVM 内的代码，多服务端到端测试对覆盖率没有贡献，而且慢、不稳定 |
| 框架版本 | Spring Boot 4.1.4（`spring-boot-starter-parent` 作为父 POM） | Spring Boot 3.5；4.2.x；导入 BOM 而非继承 parent | 3.5 的开源支持已于 2026-06-30 结束；4.1 已有多个补丁版本，生态适配成熟，开源支持到 2027-07-31，覆盖截止日期与部署；继承 parent 配置最少。代价是网上多数教程基于 3.x（Jackson 3、starter 拆分等需注意） |

### 待定问题 (Open Questions)

- [ ] 支付期限、网关调用超时、对账间隔的具体数值（当前假设：15 分钟、5 秒、30 秒）。
- [ ] 已完成订单取消后的退货流程是否需要“退货确认”步骤，还是退款同时直接恢复库存。

## 时间计划

核心功能和 95% 覆盖率必须在 12 月 31 日前完成；1 月 1 日之后只做加分项和文档，1 月 6 日留作缓冲。

*Chart: 核心功能 12 月 31 日前完成，云部署排在最后、可以砍掉 (开发计划 · 7 个阶段、1 个检查点)*

单人开发计划，2026 年 12 月 22 日至 2027 年 1 月 6 日\
基础设施与骨架\
Auth 与 Inventory\
Order 与 Payment\
失败场景与覆盖率\
核心完成检查点\
取消退款与指标\
GCP 部署\
文档定稿与彩排\
提交截止

12 月 31 日检查点规则：核心流程或覆盖率未达标时，砍掉云部署，把 1 月 3–4 日用于补测试和修复；改进项中指标看板优先于取消退款，因为它同时服务于云部署的监控要求。
