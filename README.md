# 电子图书馆服务系统（E-Library Service）

> 单体架构的电子图书馆后端服务：读者可浏览、检索、借阅并在线阅读数字内容（电子书）。
> 借阅采用**押金制**——借书扣押金、按时还书全额退还、逾期则押金优先抵扣逾期费，全程走**站内钱包**资金闭环；
> 借还支持**登录 token / 身份证件 / 借书卡**三种身份办理，适配读者自助柜台与管理员代办场景。
> 技术栈：Spring Boot 2.7.18 + MyBatis-Plus 3.5.3.2 + MySQL 8 + Redis（可选）+ Java 8，单 jar 独立部署。

## 目录

- [一、系统简介](#一系统简介)
- [二、需求实现清单](#二需求实现清单)
- [三、系统架构](#三系统架构)
- [四、核心业务设计与实现思路](#四核心业务设计与实现思路)
- [五、接口一览](#五接口一览)
- [六、核心功能实现亮点](#六核心功能实现亮点)
- [七、运行方式](#七运行方式)
- [八、单元测试](#八单元测试)
- [九、已知限制与后续迭代方向](#九已知限制与后续迭代方向)

---

## 一、系统简介

**系统定位**：面向图书馆读者的数字内容借阅平台，覆盖"找书 → 借书 → 还书 → 费用结算"完整链路，
并配套站内钱包、借书卡、违约金、支付流水等资金功能。

**业务场景**：

| 场景 | 说明 |
|---|---|
| 读者本人办理 | 登录获取 token，在线浏览、借阅、归还、在线阅读 |
| 自助柜台办理 | 无需登录，凭身份证件或借书卡在柜台机器上借书、还书 |
| 管理员代办 | 管理员登录后，凭证件信息为读者办理借还与逾期费结算 |

**核心业务规则**（均可通过 `application.properties` 配置调整）：

| 规则 | 默认值 | 说明 |
|---|---|---|
| 借期 | 14 天 | 统一借期，逾期产生违约金 |
| 借书押金 | 50 元/本 | 借书时从钱包扣除，作为逾期费担保 |
| 逾期费 | 1 元/天 | 逾期天数按小时向上取整，最少 1 天 |
| 办卡费 | 20 元 | 办借书卡时扣除（借书卡为可选身份凭证，非借书前提） |

---

## 二、需求实现清单

| 需求 | 接口 | 认证 | 说明 |
|---|---|---|---|
| 浏览书籍 | `POST /books/queryPage` | 否 | 分页 + 书名/作者/ISBN 关键词 + 分类过滤，仅返回上架图书 |
| 查询书籍详细资料 | `POST /books/detail` | 否 | 详情含分类名称、库存 |
| 图书分类查询 | `POST /categories/queryPage` | 否 | 支持按 id/名称/描述过滤 |
| 新增 / 修改 / 删除图书 | `POST /books/create`、`/update`、`/delete` | 是 | 校验库存合法性与 ISBN 唯一；有借阅中记录的图书拒绝删除；修改/删除后驱逐详情缓存 |
| 借阅书籍（押金制） | `POST /borrows/create` | 否（身份三选一） | 凭登录 token / 身份证件 / 借书卡识别借阅人；扣押金 + 扣库存 |
| 归还书籍（退押金/结算逾期费） | `POST /borrows/return` | 否（身份三选一） | 按时全额退押金；逾期押金抵扣优先、差额退还、不足挂账 |
| 查看目前已借阅的书籍 | `POST /borrows/queryCurrent` | 是 | 含押金状态、逾期天数、预计违约金 |
| 阅读数位内容 | `POST /borrows/read` | 是 | 校验"借阅中 + 本人"后返回内容地址 |
| 用户登录（获取 token） | `POST /auth/login` | 否 | 返回 token，后续放入 `X-User` 请求头 |
| 钱包充值 / 查询余额 | `POST /wallet/recharge`、`/wallet/detail` | 是 | 首次充值自动开户；单次上限 10000 元 |
| 办借书卡 / 查卡 / 退卡退钱 | `POST /cards/create`、`/detail`、`/cancel` | 是 | 办卡扣费；退卡需无在借图书、无欠费，注销后退回钱包余额 |
| 支付违约金（挂账结清） | `POST /penalties/pay` | 是 | 只扣剩余部分（违约金 − 押金已抵扣），杜绝重复计费 |
| 违约金 / 支付流水查询 | `POST /penalties/queryPage`、`/payments/queryPage` | 是 | 违约金支持仅查未支付；流水完整还原资金轨迹 |

---

## 三、系统架构

### 3.1 架构总览（单体 + 本地事务）

```
                      ┌──────────────────────────────────────────────┐
                      │      library-service（单进程单 jar，:8082）     │
  X-User 请求头(token)  │  ┌──────────┐ ┌──────────┐ ┌──────────┐      │
 ────────────────────► │  │  认证域   │ │  书目域   │ │  流通域   │      │
  拦截器 + TokenService │  │ /auth    │ │ /books   │◄┤ /borrows │      │
  无状态校验 → UserContext│  │ 登录/签发 │ │ /categories │ 借阅/归还/阅读│  │
                      │  └──────────┘ └────┬─────┘ └────┬─────┘      │
                      │                    ▼            ▼            │
                      │           ┌──────────────────────────┐       │
                      │           │  支付域 /wallet /cards     │       │
                      │           │  /payments /penalties     │       │
                      │           └────────────┬─────────────┘       │
                      │            同库同事务（本地事务回滚）           │
                      │                        ▼                     │
                      │           MySQL 单库 library（8 张表）          │
                      │           Redis 图书详情缓存（可选，自动降级）    │
                      └──────────────────────────────────────────────┘
```

**为什么单体化**：借阅流程（扣库存 → 扣押金 → 写借阅记录 → 写流水）跨多张表，单体同库下全部退化为
**一个本地事务**，任一步失败整体回滚、无需分布式补偿代码；领域边界通过包结构保留，未来可按包拆分演进为微服务。

### 3.2 技术栈

| 组件 | 选型 | 用途 |
|---|---|---|
| Spring Boot | 2.7.18（Java 8 兼容的最终 2.x 版） | Web MVC、事务、缓存抽象 |
| MyBatis-Plus | 3.5.3.2 | ORM、Lambda 查询、分页插件、审计字段自动填充 |
| MySQL | 8.0 | 单库存储全部业务表 |
| Redis（可选） | spring-boot-starter-data-redis | 仅图书详情缓存；不可用时自动降级直连数据库 |
| springfox Swagger | 3.0.0 | 接口文档 |
| Hutool / Lombok | 5.8.25 / 最新 | 日期计算、流水号生成、样板代码 |

### 3.3 分层与包结构（根包 `com.library`）

```
com.library
├── LibraryServiceApplication        # 唯一启动类
├── application                      # 业务层
│   ├── controller                   # 控制器（认证/图书/分类/借阅/钱包/借书卡/流水/违约金）
│   ├── service + service/impl       # 服务接口与实现（继承 MP IService/ServiceImpl）
│   ├── mapper                       # 数据访问层（@Mapper；原子 SQL 在 resources/mybatis/mappers/*.xml）
│   ├── model                        # entity / enums / request / response
│   ├── intercepters                 # 身份拦截器（token 校验 → UserContext）
│   └── support                      # UserContext（ThreadLocal 用户上下文）
└── infrastructure                   # 基础设施层
    ├── common                       # 常量 / 异常体系 / 工具类
    ├── config                       # MP 分页与自动填充 / Redis 缓存降级 / 拦截器注册
    ├── security                     # LoginUser / MyUserDetails / TokenService
    └── web                          # CommonRequest/CommonResponse 信封、全局异常、Swagger、BaseEntity
```

**分层约束**：Controller 只做参数校验与信封包装，业务逻辑全在 Service，资金/库存 SQL 只出现在 Mapper；
依赖方向 borrow → book（进程内调用）+ payment（钱包/卡/违约金）；payment 反向只依赖借阅域 Mapper（非服务），避免循环依赖。

### 3.4 数据库设计（单库 `library`，8 张表，DDL 见 `sql/library.sql`）

| 表 | 职责 | 关键设计 |
|---|---|---|
| book_category | 图书分类 | — |
| book | 图书（电子书无物理副本，`total_copies` = 数字授权总数） | `uk_isbn` 唯一；库存恒 ≥ 0 |
| library_user | 用户 | `login_name`/`id_no` 唯一；`role` 区分读者/管理员 |
| borrow_record | 借阅记录 | `deposit_amount`/`deposit_status` 押金流转；`uk_user_active(user_id, active_book_id)` 防重复借阅 |
| wallet | 钱包（用户 1:1） | `uk_user_id` 唯一；余额恒 ≥ 0 |
| library_card | 借书卡 | `uk_card_active(active_user_id)` 一人一卡、注销可重办 |
| payment_record | 支付流水（只追加） | type/direction/balance_after/biz_no 完整还原资金轨迹 |
| penalty_record | 违约金 | `paid_amount` 记录押金已抵扣金额；未支付 = 挂账 |

金额一律 `DECIMAL` 存储、Java 侧 `BigDecimal` 运算，资金数据禁用浮点。

---

## 四、核心业务设计与实现思路

### 4.1 押金制借阅闭环（核心模型）

```
借书：识别身份（登录 token / 身份证件 / 借书卡）
  → 校验无未结清违约金（"先清欠、后借书"）
  → 校验图书存在且上架、未重复借阅
  → 原子扣库存 → 原子扣押金 50 元 → 写借阅记录（押金状态=押金中）

还书：原子置为已归还（带 status 条件，幂等）→ 回补库存
  按时归还 → 押金全额退回钱包（流水：押金退还）
  逾期归还 → 逾期费 = 逾期天数 × 1 元/天
     押金 ≥ 逾期费：押金抵扣逾期费，剩余押金退回（流水：违约金[押金抵扣] + 押金退还差额）
     押金 < 逾期费：押金全额抵扣，剩余欠费挂账（结清前禁止再借，pay 接口结清）
```

**押金的意义**：押金是逾期费的担保——抵扣优先、差额退还、不足挂账，钱包只补差额，杜绝"借了不还"的坏账风险。

### 4.2 借阅身份三选一（自助柜台 / 管理员代办）

`/borrows/create`、`/borrows/return` 不强制登录，请求体按以下优先级识别借阅人：

1. **身份证件**：`idCardNo`（+ 可选 `idCardName` 配对校验）→ 自助柜台 / 管理员登录后代读者办理；
2. **借书卡**：`cardNo` → 凭卡识别持卡人；
3. **登录用户**：`X-User` token → 读者本人办理。

三者皆无返回 401；归还时校验操作者与借阅记录归属一致（越权 403）。
读者自助办理与管理员代办**共用同一套接口与同一套资金结算逻辑**。

### 4.3 资金闭环与对账

- 钱包按用户 1:1，**每一笔余额变动必落一条支付流水**（type：充值/办卡费/押金收取/违约金/退卡退款/押金退还
  × direction：入账/出账 × balance_after 余额快照 × biz_no 业务单号），资金轨迹完整可对账；
- 充值懒开户（首次充值自动建钱包，唯一索引兜底并发）；退卡 = 原子注销 + 余额全额退回（账面退款流水表达资金去向）。

### 4.4 关键设计决策

| 决策 | 方案 | 理由 |
|---|---|---|
| 并发扣库存/扣款 | 原子 UPDATE（`WHERE available_copies > 0` / `WHERE balance >= 金额`） | 行锁串行化，库存永不为负、钱包永不透支，零锁框架 |
| 图书修改/删除与并发借阅互斥 | `SELECT ... FOR UPDATE` 锁 book 行后再检查/修改/删除（v7 并发优化） | 与借阅的原子扣减（UPDATE 行锁）排队互斥：并发修改不丢更新、"借阅中检查→删除"窗口无新借阅插入、总副本数校验与借出中数量一致 |
| 防重复借阅/一人一卡 | "部分唯一索引"：`active_book_id`/`active_user_id` 活跃时占位、结束后置 NULL | MySQL 唯一索引允许多个 NULL，归还/注销后可再次借阅/办卡 |
| 并发唯一索引冲突转译 | `DuplicateKeyException` 捕获后按索引名转译 409（ISBN 撞号/重复借阅/流水号撞号） | 并发兜底不返回 500，业务语义精确（v7：借阅按 `uk_user_active`/`uk_borrow_no` 区分文案） |
| 归还幂等 | 带 status 条件的原子 UPDATE，重复归还影响 0 行 | 并发重复归还只会成功一个，不重复结算资金 |
| 违约金支付不双重扣款 | `SELECT ... FOR UPDATE` 锁 penalty 行后再扣款/置已支付（v8） | 并发重复支付串行化：后到者锁行后看到"已支付"直接 409，不触碰钱包；条件更新 0 行兜底异常回滚 |
| 退卡退款与借书押金互斥 | 借书与退卡都先锁 `library_user` 行（v8） | 同一用户操作串行化：退卡先提交 → 借书扣款因余额清零失败；借书先提交 → 退卡看到新借阅被拒绝，押金不会被退款冲销 |
| 在线阅读校验与归还互斥 | `SELECT ... FOR UPDATE` 锁 borrow_record 行（v8） | 与归还的带 status 条件 UPDATE 同行走锁排队：归还先提交则 409 阅读授权终止；地址为一次性授权，内容服务器最终校验兜底 |
| 逾期状态 | 计算属性（借阅中 && now > due_time），不落库、无定时任务 | 违约金在归还时刻一次性结算，无需调度系统 |
| 余额不足还书 | 挂账而非拒绝归还（归还照常成功，欠费记未支付） | 归还意愿优先于收费，配合"结清前禁止再借"形成闭环 |
| 登录认证 | token = 用户信息 JSON + Base64（自含 expireTime），拦截器无状态校验 | 无服务端会话存储；缺失/非法/过期分级返回 401 |
| 接口规范 | 全部 POST + @RequestBody；查询用 `CommonRequest{pageNo,pageSize,data}` 信封，响应 `CommonResponse{code,msg,data,total}`（HTTP 恒 200，code 对齐 200/400/401/403/404/409/500） | 与参考工程风格完全统一 |
| 缓存策略 | 仅缓存图书详情（30 分钟 TTL）；库存变更 @CacheEvict 精确驱逐；CacheErrorHandler 优雅降级 | 缓存是加速项而非数据源——Redis 缺失/宕机仅记 WARN，业务穿透直连数据库，部署只需 MySQL |

---

## 五、接口一览

> 接口规范：全部 POST + @RequestBody；查询类入参统一用 `CommonRequest{pageNo, pageSize, data}` 信封承载。

| 方法 | 路径 | 认证 | 入参 | 说明 |
|---|---|---|---|---|
| POST | `/auth/login` | 否 | `{loginName, password}` | 登录，返回 token（放 X-User 请求头） |
| POST | `/books/queryPage` | 否 | `{pageNo, pageSize, data:{keyword, categoryId}}` | 分页浏览上架书籍 |
| POST | `/books/detail` | 否 | `{bookId}` | 图书详情（含分类、库存，Redis 缓存） |
| POST | `/books/create` | 是 | `BookSaveRequest` | 新增图书（校验库存合法性、ISBN 唯一） |
| POST | `/books/update` | 是 | `BookSaveRequest`（id 必传） | 修改图书，驱逐详情缓存 |
| POST | `/books/delete` | 是 | `{id}` | 删除图书（借阅中保护） |
| POST | `/categories/queryPage` | 否 | `{pageNo, pageSize, data:{id, name, description}}` | 分类分页查询 |
| POST | `/borrows/create` | 否（三选一） | `{bookId, idCardNo?, idCardName?, cardNo?}` | 借书（扣押金 + 扣库存） |
| POST | `/borrows/return` | 否（三选一） | `{borrowId, idCardNo?, idCardName?, cardNo?}` | 归还（退押金/押金抵扣结算） |
| POST | `/borrows/queryCurrent` | 是 | `{}` | 我的借阅中列表（含逾期信息） |
| POST | `/borrows/read` | 是 | `{borrowId}` | 在线阅读内容地址 |
| POST | `/wallet/recharge` | 是 | `{amount}` | 充值（懒开户，上限 10000 元） |
| POST | `/wallet/detail` | 是 | `{}` | 余额查询 |
| POST | `/cards/create` | 是 | `{}` | 办借书卡（扣办卡费 20 元） |
| POST | `/cards/detail` | 是 | `{}` | 我的借书卡 |
| POST | `/cards/cancel` | 是 | `{}` | 退卡退钱（需无在借图书、无欠费） |
| POST | `/payments/queryPage` | 是 | `{pageNo, pageSize}` | 支付流水（倒序分页） |
| POST | `/penalties/queryPage` | 是 | `{pageNo, pageSize, data:{onlyUnpaid}}` | 违约金列表（可仅查挂账） |
| POST | `/penalties/pay` | 是 | `{penaltyId}` | 支付违约金（只扣剩余部分） |

---

## 六、核心功能实现亮点

1. **押金制资金结算**：押金充当逾期费担保——逾期费优先从押金抵扣、剩余押金退回、不足挂账；
   `penalty_record.paid_amount` 记录已抵扣金额，`pay` 接口只扣剩余部分，从根上杜绝重复计费；
2. **借还身份三选一**：登录 token / 身份证件 / 借书卡均可办理，自助柜台与管理员代办共用同一套接口、
   归属校验（403）与结算逻辑，无需额外的管理员接口面；
3. **并发安全零锁框架**：库存与钱包余额全部原子 UPDATE，行锁串行化并发扣减，永不超借/透支；
   图书修改/删除（book 行锁）、违约金支付（penalty 行锁）、退卡与借书互斥（user 行锁）、
   在线阅读校验（borrow_record 行锁）按需上锁，锁序统一无死锁（见 4.4 与 `并发优化说明.md`）；
4. **"部分唯一索引"防重**：`uk_user_active`/`uk_card_active` 用活跃占位列 + NULL 释放，
   同一用户同一本书最多一条借阅中记录、最多一张正常借书卡，且归还/注销后可复用；
5. **一致性靠本地事务**：扣库存 → 扣押金 → 写借阅记录 → 写流水同事务提交，任一失败整体回滚；
   归还结算（押金抵扣 + 挂账）与归还状态更新同样是一个原子事务；
6. **只追加的支付流水**：type + direction + balance_after + biz_no 完整还原资金轨迹，种子数据余额与流水严格对账一致；
7. **归还幂等 + 逾期计算属性化**：带 status 条件的原子 UPDATE 保证重复归还零副作用；逾期状态按需计算、
   不落库、无定时任务，违约金归还时刻一次性结算；
8. **Redis 可选、自动降级**：缓存读写异常仅记 WARN，业务穿透直连数据库，手动部署只需 MySQL；
9. **统一接口规范与错误体系**：全 POST + 信封 + 分级错误码（401 未认证/403 越权/409 状态冲突/404 不存在），
   全局异常处理器兜底不泄漏内部细节；
10. **66 个纯 Mockito 单元测试**：秒级执行、不依赖 Spring 容器与中间件，资金与认证关键路径全覆盖（见第八节）。

---

## 七、运行方式

### 7.1 环境要求

- JDK 8+、Maven 3.6+
- MySQL 8（必需）；Redis（可选，缺失时缓存自动降级）

### 7.2 部署步骤

```bash
# 1. 建库（单库 library：8 张表 + 演示数据）
mysql -uroot -p < sql/library.sql

# 2. 按本地环境修改 src/main/resources/application.properties 中的
#    spring.datasource.* 连接信息（当前配置：localhost:3306/library）

# 3. 打包
mvn clean package        # 产物 target/library-service-2.0.0.jar

# 4. 运行
java -jar target/library-service-2.0.0.jar    # 默认端口 8082（server.port 可配）
```

Swagger 接口文档：`http://localhost:8082/swagger-ui/index.html`

### 7.3 演示账号与数据（`sql/library.sql` 预置）

| 登录名/密码 | 身份证号 | 用户 | 钱包余额 | 预置场景 |
|---|---|---|---|---|
| zhangxm/123456 | 110101199001011234 | 1001 张小明（读者） | 180.00 | 已办卡；2 本借阅中：2 号书正常、**11 号书已逾期 6 天**（演示还书押金抵扣：抵 6 退 44） |
| lixh/123456 | 110101199202022345 | 1002 李小红（读者） | 50.00 | **未办卡** → 演示"凭身份证也能借书" |
| wangdl/123456 | 110101198803033456 | 1003 王大力（读者） | 7.50 | 逾期 73 天归还 7 号书：押金 50 已全额抵扣，**剩余 23 元挂账** → 演示"先清欠、后借书" |
| zhaogl/123456 | 110101198505054567 | 1004 赵管理（管理员） | — | 登录后凭证件信息为读者办理借还与费用结算 |

预置图书 12 本；3 号书库存为 0（演示"库存不足"）；1003 的钱包余额与 12 条支付流水快照严格对账一致。

### 7.4 核心流程演示（curl）

```bash
# ============ 0. 登录获取 token（读者/管理员） ============
curl -X POST http://localhost:8082/auth/login -H "Content-Type: application/json" \
     -d '{"loginName": "zhangxm", "password": "123456"}'          # 响应 data 即 token（下文 $TOKEN）

# ============ 1. 浏览书籍 / 查询详情（无需登录） ============
curl -X POST http://localhost:8082/books/queryPage -H "Content-Type: application/json" \
     -d '{"pageNo": 1, "pageSize": 5, "data": {"keyword": "Java"}}'
curl -X POST http://localhost:8082/books/detail -H "Content-Type: application/json" -d '{"bookId": 2}'

# ============ 2. 借书（扣押金 50 元，三种身份任选） ============
# 方式一：登录用户借书（1001 借 1 号书，余额 180 → 130）
curl -X POST http://localhost:8082/borrows/create -H "X-User: $TOKEN" -H "Content-Type: application/json" \
     -d '{"bookId": 1}'
# 方式二：自助柜台凭身份证借书（无需登录；1002 借 1 号书）
curl -X POST http://localhost:8082/borrows/create -H "Content-Type: application/json" \
     -d '{"bookId": 1, "idCardNo": "110101199202022345", "idCardName": "李小红"}'
# 方式三：凭借书卡借书（无需登录）
curl -X POST http://localhost:8082/borrows/create -H "Content-Type: application/json" \
     -d '{"bookId": 1, "cardNo": "LC20260901000001"}'

# ============ 3. 归还（按时退押金 / 逾期押金抵扣，三种身份任选） ============
# 逾期归还：11 号书逾期 6 天 → 逾期费 6 元从押金抵扣，退还 44 元（借阅记录 5）
curl -X POST http://localhost:8082/borrows/return -H "Content-Type: application/json" \
     -d '{"borrowId": 5, "idCardNo": "110101199001011234", "idCardName": "张小明"}'
# 管理员登录后代读者办理（凭证件信息识别读者）
curl -X POST http://localhost:8082/borrows/return -H "X-User: $ADMIN_TOKEN" -H "Content-Type: application/json" \
     -d '{"borrowId": 1, "idCardNo": "110101199001011234"}'

# ============ 4. 查看已借书籍 / 在线阅读（需登录） ============
curl -X POST http://localhost:8082/borrows/queryCurrent -H "X-User: $TOKEN" -H "Content-Type: application/json" -d '{}'

# ============ 5. 挂账结清：1003 支付剩余违约金 23 元（押金已抵扣 50） ============
curl -X POST http://localhost:8082/wallet/recharge -H "X-User: $TOKEN3" -H "Content-Type: application/json" -d '{"amount": 30.00}'
curl -X POST http://localhost:8082/penalties/pay -H "X-User: $TOKEN3" -H "Content-Type: application/json" -d '{"penaltyId": 1}'
```

---

## 八、单元测试

```bash
mvn test
```

**66 个用例全部通过**（纯 Mockito，秒级执行，不依赖 Spring 容器与外部中间件；v7 并发优化新增 6 个、v8 新增 9 个）：

| 测试类 | 用例数 | 覆盖路径 |
|---|---|---|
| BookServiceImplTest | 17 | 关键词/分类/仅上架过滤、新增缺省补齐、库存非法/ISBN 重复拦截（含库存下限：总副本数 ≥ 1、可借 ≥ 0）、ISBN 并发撞号唯一索引兜底转译、修改锁行读+总副本数低于借出中数量拦截、修改 ISBN 撞号（排除自身）、修改/删除拦截与成功 |
| BorrowRecordServiceImplTest | 23 | 借书扣押金（锁用户行）、库存不足、重复借阅、并发重复借阅唯一索引兜底、流水号撞号精确转译、违约金/余额拦截、三种身份借书、按时退押金、逾期押金足额/不足抵扣、管理员代办、归属校验、重复归还、已借列表逾期信息、在线阅读锁行校验（成功/并发归还交错/越权/内容缺失） |
| LibraryCardServiceServiceImplTest | 6 | 办卡成功/重复办卡、退卡退款（锁用户行）、有借阅中/有欠费禁退 |
| PenaltyRecordServiceImplTest | 9 | 押金全额抵扣、部分抵扣+钱包补足、部分抵扣+剩余挂账、支付剩余部分、重复/越权/余额不足、并发重复支付行级锁拦截、条件更新 0 行兜底 |
| WalletServiceImplTest | 5 | 首次充值开户、超限拦截、扣款、余额不足、押金退还入账 |
| AuthServiceImplTest | 2 | 登录签发 token、用户名或密码错误 |
| TokenServiceTest | 4 | 签发-解析往返、无 token、token 非法、token 过期 |

---

## 九、已知限制与后续迭代方向

| 限制 | 后续迭代方向 |
|---|---|
| 无真实支付渠道，退款为账面退款 | 支付流水挂渠道单号，接入微信/支付宝 |
| 违约金按归还时刻一次性结算，挂账期不递增 | 定时任务按天累计 + 幂等结算 |
| 借期统一 14 天 | book/borrow 增加差异化借期 |
| token 为 Base64 自包含、无签名；演示环境密码明文存储 | 换 JWT 签名 + BCrypt 加盐哈希；引入 Spring Security 做角色权限（图书管理目前仅要求登录，管理员角色隔离列为演进方向） |
| 在线阅读拿到内容地址后的归还无法撤回已发出的地址 | 校验时刻（锁行）记录确为借阅中；地址为一次性授权，最终校验以内容服务器为准 |
| 单库单进程 | 数据量增长后按包拆分（book/borrow/payment）微服务化 |
| 无管理端界面（图书上下架/定价维护靠 SQL） | 增加管理端 API + 权限隔离 |
