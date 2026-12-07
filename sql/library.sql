-- =====================================================================
-- 电子图书馆服务系统 数据库初始化脚本（v4 押金制）
-- 说明（见 DESIGN.md 4.1/4.2）：
--   单库 library：库存、借阅、钱包、借书卡、支付流水、违约金同库同事务。
-- v4 变化：借书费改为押金制（borrow_record.deposit_amount/deposit_status）；
--   library_user 新增身份证号（自助柜台识别）与角色（管理员）；
--   penalty_record 新增已抵扣金额（押金抵扣后剩余挂账）。
-- 执行方式（手动部署，无 Docker）：
--   Windows:  mysql -uroot -p < sql\library.sql
--   Linux:    mysql -uroot -p < sql/library.sql
--   （连接参数与 application.properties 中 spring.datasource.* 保持一致）
-- =====================================================================

-- ------------------------- 1. 建库 -------------------------
CREATE DATABASE IF NOT EXISTS library DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE library;

-- ------------------------- 2. 书目域 -------------------------

-- 图书分类表
CREATE TABLE IF NOT EXISTS book_category (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '分类编号',
    name        VARCHAR(64)  NOT NULL COMMENT '分类名称',
    description VARCHAR(255) DEFAULT NULL COMMENT '分类描述',
    sort        INT          NOT NULL DEFAULT 0 COMMENT '排序号（越小越靠前）',
    create_by   VARCHAR(64)  DEFAULT NULL COMMENT '创建者',
    create_time DATETIME     DEFAULT NULL COMMENT '创建时间',
    update_by   VARCHAR(64)  DEFAULT NULL COMMENT '更新者',
    update_time DATETIME     DEFAULT NULL COMMENT '更新时间',
    remark      VARCHAR(255) DEFAULT NULL COMMENT '备注',
    PRIMARY KEY (id)
) ENGINE = InnoDB COMMENT ='图书分类表';

-- 图书表
-- 领域说明：电子书无物理副本，total_copies = 可同时借出的数字授权数，
-- available_copies 为其剩余量（并发扣减，永不为负）。
CREATE TABLE IF NOT EXISTS book (
    id               BIGINT       NOT NULL AUTO_INCREMENT COMMENT '图书编号',
    title            VARCHAR(128) NOT NULL COMMENT '书名',
    author           VARCHAR(64)  NOT NULL COMMENT '作者',
    isbn             VARCHAR(32)  DEFAULT NULL COMMENT 'ISBN 国际标准书号',
    category_id      BIGINT       DEFAULT NULL COMMENT '分类编号',
    publisher        VARCHAR(64)  DEFAULT NULL COMMENT '出版社',
    publish_date     DATE         DEFAULT NULL COMMENT '出版日期',
    description      TEXT         COMMENT '内容简介',
    cover_url        VARCHAR(255) DEFAULT NULL COMMENT '封面地址',
    content_url      VARCHAR(255) DEFAULT NULL COMMENT '数字内容地址（仅借阅后经 read 接口返回）',
    total_copies     INT          NOT NULL DEFAULT 1 COMMENT '总副本数（数字授权总数）',
    available_copies INT          NOT NULL DEFAULT 1 COMMENT '可借副本数',
    status           TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：1-上架 0-下架',
    create_by        VARCHAR(64)  DEFAULT NULL COMMENT '创建者',
    create_time      DATETIME     DEFAULT NULL COMMENT '创建时间',
    update_by        VARCHAR(64)  DEFAULT NULL COMMENT '更新者',
    update_time      DATETIME     DEFAULT NULL COMMENT '更新时间',
    remark           VARCHAR(255) DEFAULT NULL COMMENT '备注',
    PRIMARY KEY (id),
    UNIQUE KEY uk_isbn (isbn),
    KEY idx_category (category_id)
) ENGINE = InnoDB COMMENT ='图书表';

-- ------------------------- 3. 流通域 -------------------------

-- 图书馆用户表
-- v3 登录认证：login_name（唯一）与 password；v4 自助柜台：id_no（身份证号）与 role（管理员）。
-- 演示环境密码明文存储（123456），生产必须加盐哈希（见 DESIGN.md H10）。
CREATE TABLE IF NOT EXISTS library_user (
    id          BIGINT       NOT NULL COMMENT '用户编号（token 中的 userId 与它对应）',
    name        VARCHAR(64)  NOT NULL COMMENT '姓名',
    email       VARCHAR(128) DEFAULT NULL COMMENT '邮箱',
    login_name  VARCHAR(64)  NOT NULL COMMENT '登录名（唯一）',
    password    VARCHAR(64)  NOT NULL COMMENT '登录密码（演示环境明文，生产必须加密）',
    id_no       VARCHAR(32)  DEFAULT NULL COMMENT '身份证号（v4 自助柜台/管理员凭证识别，唯一）',
    role        TINYINT      NOT NULL DEFAULT 1 COMMENT '角色：1-读者 2-管理员（v4，见 DESIGN.md H12）',
    create_by   VARCHAR(64)  DEFAULT NULL COMMENT '创建者',
    create_time DATETIME     DEFAULT NULL COMMENT '创建时间',
    update_by   VARCHAR(64)  DEFAULT NULL COMMENT '更新者',
    update_time DATETIME     DEFAULT NULL COMMENT '更新时间',
    remark      VARCHAR(255) DEFAULT NULL COMMENT '备注',
    PRIMARY KEY (id),
    UNIQUE KEY uk_login_name (login_name),
    UNIQUE KEY uk_id_no (id_no)
) ENGINE = InnoDB COMMENT ='图书馆用户表';

-- 借阅记录表
-- 核心防重设计（见 DESIGN.md D6）：
-- active_book_id 借阅中=book_id、归还后=NULL，唯一索引 uk_user_active(user_id, active_book_id)
-- 模拟"部分唯一索引"——MySQL 唯一索引允许多个 NULL。
-- v4 押金制：deposit_amount 为借阅时从钱包扣除的押金，
-- deposit_status 押金中(1) → 已结清(2)：还书时一次性结清（全额退还/抵扣逾期费）。
CREATE TABLE IF NOT EXISTS borrow_record (
    id             BIGINT        NOT NULL AUTO_INCREMENT COMMENT '记录编号',
    borrow_no      VARCHAR(32)   NOT NULL COMMENT '借阅流水号',
    user_id        BIGINT        NOT NULL COMMENT '借阅人编号',
    user_name      VARCHAR(64)   DEFAULT NULL COMMENT '借阅人姓名（冗余快照）',
    book_id        BIGINT        NOT NULL COMMENT '图书编号（软引用，无外键）',
    book_title     VARCHAR(128)  DEFAULT NULL COMMENT '图书书名（冗余快照）',
    status         TINYINT       NOT NULL DEFAULT 1 COMMENT '状态：1-借阅中 2-已归还',
    borrow_time    DATETIME      NOT NULL COMMENT '借阅时间',
    due_time       DATETIME      NOT NULL COMMENT '应还时间（借阅时间+借期）',
    return_time    DATETIME      DEFAULT NULL COMMENT '实际归还时间',
    deposit_amount DECIMAL(12,2) NOT NULL DEFAULT 0.00 COMMENT '押金（元，v4 借阅时从钱包扣除，还书时退还或抵扣逾期费）',
    deposit_status TINYINT       NOT NULL DEFAULT 1 COMMENT '押金状态：1-押金中 2-已结清（退还/抵扣完毕）',
    active_book_id BIGINT        DEFAULT NULL COMMENT '活跃借阅图书编号：借阅中=book_id，归还后=NULL（配合 uk_user_active 防重）',
    create_by      VARCHAR(64)   DEFAULT NULL COMMENT '创建者',
    create_time    DATETIME      DEFAULT NULL COMMENT '创建时间',
    update_by      VARCHAR(64)   DEFAULT NULL COMMENT '更新者',
    update_time    DATETIME      DEFAULT NULL COMMENT '更新时间',
    remark         VARCHAR(255)  DEFAULT NULL COMMENT '备注',
    PRIMARY KEY (id),
    UNIQUE KEY uk_borrow_no (borrow_no),
    UNIQUE KEY uk_user_active (user_id, active_book_id),
    KEY idx_user_status (user_id, status),
    KEY idx_book (book_id)
) ENGINE = InnoDB COMMENT ='借阅记录表';

-- ------------------------- 4. 支付域（v2 新增，v4 押金制） -------------------------

-- 钱包表
-- 领域说明（见 DESIGN.md 4.3）：钱包按用户 1:1，余额恒 >= 0；
-- 扣钱走原子 UPDATE（WHERE balance >= 金额），与库存扣减同一并发控制模式，永不透支。
CREATE TABLE IF NOT EXISTS wallet (
    id          BIGINT        NOT NULL AUTO_INCREMENT COMMENT '钱包编号',
    user_id     BIGINT        NOT NULL COMMENT '用户编号（1:1）',
    balance     DECIMAL(12,2) NOT NULL DEFAULT 0.00 COMMENT '余额（元，恒 >= 0）',
    create_by   VARCHAR(64)   DEFAULT NULL COMMENT '创建者',
    create_time DATETIME      DEFAULT NULL COMMENT '创建时间',
    update_by   VARCHAR(64)   DEFAULT NULL COMMENT '更新者',
    update_time DATETIME      DEFAULT NULL COMMENT '更新时间',
    remark      VARCHAR(255)  DEFAULT NULL COMMENT '备注',
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_id (user_id)
) ENGINE = InnoDB COMMENT ='钱包表';

-- 借书卡表
-- 防一人多卡（与 borrow_record 同一模式，见 DESIGN.md D6）：
-- active_user_id 办卡时=user_id、注销时=NULL，唯一索引 uk_card_active(active_user_id)。
-- v4：借书不再强制办卡，卡是三种借阅身份之一（凭卡号识别）。
CREATE TABLE IF NOT EXISTS library_card (
    id             BIGINT        NOT NULL AUTO_INCREMENT COMMENT '卡片编号',
    card_no        VARCHAR(32)   NOT NULL COMMENT '卡号（LC 前缀）',
    user_id        BIGINT        NOT NULL COMMENT '持卡人编号',
    user_name      VARCHAR(64)   DEFAULT NULL COMMENT '持卡人姓名（冗余快照）',
    status         TINYINT       NOT NULL DEFAULT 1 COMMENT '状态：1-正常 2-已注销',
    issue_time     DATETIME      DEFAULT NULL COMMENT '办卡时间',
    cancel_time    DATETIME      DEFAULT NULL COMMENT '注销时间',
    card_fee       DECIMAL(10,2) NOT NULL DEFAULT 0.00 COMMENT '办卡费快照（元）',
    active_user_id BIGINT        DEFAULT NULL COMMENT '活跃持卡人编号：办卡时=user_id，注销后=NULL（配合 uk_card_active 防一人多卡）',
    create_by      VARCHAR(64)   DEFAULT NULL COMMENT '创建者',
    create_time    DATETIME      DEFAULT NULL COMMENT '创建时间',
    update_by      VARCHAR(64)   DEFAULT NULL COMMENT '更新者',
    update_time    DATETIME      DEFAULT NULL COMMENT '更新时间',
    remark         VARCHAR(255)  DEFAULT NULL COMMENT '备注',
    PRIMARY KEY (id),
    UNIQUE KEY uk_card_no (card_no),
    UNIQUE KEY uk_card_active (active_user_id),
    KEY idx_user (user_id)
) ENGINE = InnoDB COMMENT ='借书卡表';

-- 支付流水表
-- 领域说明（见 DESIGN.md 4.3）：钱包每一笔资金变动落一条流水（只追加、不修改）；
-- v4 流水类型：1-充值 2-办卡费 3-押金收取 4-违约金 5-退卡退款 6-押金退还。
CREATE TABLE IF NOT EXISTS payment_record (
    id            BIGINT        NOT NULL AUTO_INCREMENT COMMENT '流水编号',
    payment_no    VARCHAR(32)   NOT NULL COMMENT '支付流水号',
    user_id       BIGINT        NOT NULL COMMENT '用户编号',
    type          TINYINT       NOT NULL COMMENT '流水类型：1-充值 2-办卡费 3-押金收取 4-违约金 5-退卡退款 6-押金退还',
    direction     TINYINT       NOT NULL COMMENT '方向：1-入账（余额增加） 2-出账（余额减少）',
    amount        DECIMAL(12,2) NOT NULL COMMENT '金额（元，恒为正数）',
    balance_after DECIMAL(12,2) NOT NULL COMMENT '变动后余额快照（元）',
    biz_no        VARCHAR(64)   DEFAULT NULL COMMENT '关联业务单号（充值单号/卡号/借阅流水号/违约金流水号）',
    create_by     VARCHAR(64)   DEFAULT NULL COMMENT '创建者',
    create_time   DATETIME      DEFAULT NULL COMMENT '创建时间',
    update_by     VARCHAR(64)   DEFAULT NULL COMMENT '更新者',
    update_time   DATETIME      DEFAULT NULL COMMENT '更新时间',
    remark        VARCHAR(255)  DEFAULT NULL COMMENT '备注（如：押金抵扣）',
    PRIMARY KEY (id),
    UNIQUE KEY uk_payment_no (payment_no),
    KEY idx_user_time (user_id, create_time)
) ENGINE = InnoDB COMMENT ='支付流水表';

-- 违约金记录表
-- 领域说明（见 DESIGN.md D12/D17）：归还逾期图书时按 逾期天数 × 日费率 生成；
-- v4 押金制：paid_amount 为已付/已抵扣金额（押金抵扣优先，剩余部分钱包支付或挂账）。
CREATE TABLE IF NOT EXISTS penalty_record (
    id           BIGINT        NOT NULL AUTO_INCREMENT COMMENT '记录编号',
    penalty_no   VARCHAR(32)   NOT NULL COMMENT '违约金流水号',
    borrow_id    BIGINT        NOT NULL COMMENT '关联借阅记录编号',
    user_id      BIGINT        NOT NULL COMMENT '用户编号',
    book_id      BIGINT        DEFAULT NULL COMMENT '图书编号（冗余快照）',
    book_title   VARCHAR(128)  DEFAULT NULL COMMENT '图书书名（冗余快照）',
    overdue_days INT           NOT NULL COMMENT '逾期天数（向上取整，最少 1 天）',
    amount       DECIMAL(12,2) NOT NULL COMMENT '违约金金额（元）',
    paid_amount  DECIMAL(12,2) NOT NULL DEFAULT 0.00 COMMENT '已付/已抵扣金额（元，v4：押金抵扣 + 钱包支付）',
    status       TINYINT       NOT NULL DEFAULT 1 COMMENT '状态：1-未支付（挂账） 2-已支付',
    paid_time    DATETIME      DEFAULT NULL COMMENT '支付时间',
    create_by    VARCHAR(64)   DEFAULT NULL COMMENT '创建者',
    create_time  DATETIME      DEFAULT NULL COMMENT '创建时间',
    update_by    VARCHAR(64)   DEFAULT NULL COMMENT '更新者',
    update_time  DATETIME      DEFAULT NULL COMMENT '更新时间',
    remark       VARCHAR(255)  DEFAULT NULL COMMENT '备注',
    PRIMARY KEY (id),
    UNIQUE KEY uk_penalty_no (penalty_no),
    KEY idx_user_status (user_id, status)
) ENGINE = InnoDB COMMENT ='违约金记录表';

-- ------------------------- 5. 示例数据 -------------------------

-- 图书分类
INSERT INTO book_category (id, name, description, sort, create_time, update_time) VALUES
(1, '计算机', '计算机科学与技术', 1, NOW(), NOW()),
(2, '文学', '中外文学作品', 2, NOW(), NOW()),
(3, '历史', '历史读物', 3, NOW(), NOW()),
(4, '经济管理', '经济与管理类', 4, NOW(), NOW()),
(5, '科幻', '科幻小说', 5, NOW(), NOW()),
(6, '科普', '科学普及读物', 6, NOW(), NOW());

-- 图书（status 均为上架；3 号书库存为 0，用于演示"库存不足"场景）
INSERT INTO book (id, title, author, isbn, category_id, publisher, publish_date, description, cover_url, content_url, total_copies, available_copies, status, create_time, update_time) VALUES
(1, 'Java编程思想', 'Bruce Eckel', '9787111213826', 1, '机械工业出版社', '2007-06-01', 'Java 经典入门书籍，系统讲解面向对象思想与 Java 语言特性。', 'https://example.com/covers/1.jpg', 'https://example.com/ebooks/1.pdf', 5, 5, 1, NOW(), NOW()),
(2, '深入理解Java虚拟机', '周志明', '9787111421900', 1, '机械工业出版社', '2019-12-01', '全面讲解 JVM 内存管理、类加载与编译优化，Java 进阶必读。', 'https://example.com/covers/2.jpg', 'https://example.com/ebooks/2.pdf', 3, 2, 1, NOW(), NOW()),
(3, '算法导论', 'Thomas H. Cormen', '9787111407010', 1, '机械工业出版社', '2012-12-01', '算法领域的经典教材，覆盖排序、图算法与数据结构。', 'https://example.com/covers/3.jpg', 'https://example.com/ebooks/3.pdf', 2, 0, 1, NOW(), NOW()),
(4, '活着', '余华', '9787506365437', 2, '作家出版社', '2012-08-01', '讲述一个人一生的故事，中国当代文学代表作。', 'https://example.com/covers/4.jpg', 'https://example.com/ebooks/4.pdf', 10, 10, 1, NOW(), NOW()),
(5, '百年孤独', '加西亚·马尔克斯', '9787544253994', 2, '南海出版公司', '2011-06-01', '魔幻现实主义文学代表作，布恩迪亚家族七代人的传奇。', 'https://example.com/covers/5.jpg', 'https://example.com/ebooks/5.pdf', 4, 4, 1, NOW(), NOW()),
(6, '人类简史', '尤瓦尔·赫拉利', '9787508647357', 3, '中信出版社', '2014-11-01', '从认知革命到科学革命，重新审视人类发展历程。', 'https://example.com/covers/6.jpg', 'https://example.com/ebooks/6.pdf', 6, 6, 1, NOW(), NOW()),
(7, '明朝那些事儿', '当年明月', '9787801656087', 3, '中国海关出版社', '2009-04-01', '用幽默笔法讲述明朝三百年历史。', 'https://example.com/covers/7.jpg', 'https://example.com/ebooks/7.pdf', 8, 8, 1, NOW(), NOW()),
(8, '经济学原理', '曼昆', '9787301150863', 4, '北京大学出版社', '2009-04-01', '经济学入门经典教材，十大经济学原理贯穿全书。', 'https://example.com/covers/8.jpg', 'https://example.com/ebooks/8.pdf', 3, 3, 1, NOW(), NOW()),
(9, '三体', '刘慈欣', '9787536692930', 5, '重庆出版社', '2008-01-01', '雨果奖获奖作品，地球文明与三体文明的碰撞。', 'https://example.com/covers/9.jpg', 'https://example.com/ebooks/9.pdf', 7, 6, 1, NOW(), NOW()),
(10, '银河帝国：基地', '艾萨克·阿西莫夫', '9787539947945', 5, '江苏文艺出版社', '2012-05-01', '科幻史诗奠基之作，心理史学预测银河未来。', 'https://example.com/covers/10.jpg', 'https://example.com/ebooks/10.pdf', 5, 5, 1, NOW(), NOW()),
(11, '时间简史', '史蒂芬·霍金', '9787535732309', 6, '湖南科学技术出版社', '2010-04-01', '从大爆炸到黑洞，探索宇宙的起源与命运。', 'https://example.com/covers/11.jpg', 'https://example.com/ebooks/11.pdf', 4, 3, 1, NOW(), NOW()),
(12, '自私的基因', '理查德·道金斯', '9787508647845', 6, '中信出版社', '2012-09-01', '以基因视角解释进化论，重塑生命观。', 'https://example.com/covers/12.jpg', 'https://example.com/ebooks/12.pdf', 5, 5, 1, NOW(), NOW());

-- 演示用户（登录名/密码：zhangxm/123456、lixh/123456、wangdl/123456、zhaogl/123456）
-- 1001：办卡 + 余额充足 → 演示完整"押金借书/按时退押金/逾期抵扣"链路（11 号书逾期 6 天在借）；
-- 1002：有钱未办卡 → 演示"凭身份证也能借书"（借书不再强制办卡）；
-- 1003：有卡有 23 元违约金剩余挂账（押金已抵扣 50）→ 演示"先清欠、后借书"；
-- 1004：管理员 → 登录后凭证件信息为读者办理借还（见 DESIGN.md H12）。
INSERT INTO library_user (id, name, email, login_name, password, id_no, role, create_time, update_time) VALUES
(1001, '张小明', 'zhangxiaoming@example.com', 'zhangxm', '123456', '110101199001011234', 1, NOW(), NOW()),
(1002, '李小红', 'lixiaohong@example.com', 'lixh', '123456', '110101199202022345', 1, NOW(), NOW()),
(1003, '王大力', 'wangdali@example.com', 'wangdl', '123456', '110101198803033456', 1, NOW(), NOW()),
(1004, '赵管理', 'zhaoguanli@example.com', 'zhaogl', '123456', '110101198505054567', 2, NOW(), NOW());

-- 钱包（余额与下方支付流水快照严格对账一致）
INSERT INTO wallet (id, user_id, balance, create_time, update_time) VALUES
(1, 1001, 180.00, NOW(), NOW()),
(2, 1002, 50.00, NOW(), NOW()),
(3, 1003, 7.50, NOW(), NOW());

-- 借书卡（active_user_id 占位唯一索引；1002 未办卡——v4 凭身份证同样可以借书）
INSERT INTO library_card (id, card_no, user_id, user_name, status, issue_time, cancel_time, card_fee, active_user_id, create_time, update_time) VALUES
(1, 'LC20260901000001', 1001, '张小明', 1, DATE_SUB(NOW(), INTERVAL 15 DAY), NULL, 20.00, 1001, NOW(), NOW()),
(2, 'LC20260901000002', 1003, '王大力', 1, DATE_SUB(NOW(), INTERVAL 10 DAY), NULL, 20.00, 1003, NOW(), NOW());

-- 借阅记录（押金均为 50 元/本）：
-- 1001：2 条借阅中（2 号书正常；11 号书已逾期 6 天）+ 1 条按时归还（4 号书，押金已退还）；
-- 1003：1 条借阅中（9 号书）+ 1 条逾期归还（7 号书，逾期 73 天，押金 50 全部抵扣、剩余 23 挂账）。
INSERT INTO borrow_record (id, borrow_no, user_id, user_name, book_id, book_title, status, borrow_time, due_time, return_time, deposit_amount, deposit_status, active_book_id, create_time, update_time) VALUES
(1, 'BR2026091600010001', 1001, '张小明', 2, '深入理解Java虚拟机', 1, DATE_SUB(NOW(), INTERVAL 3 DAY), DATE_ADD(NOW(), INTERVAL 11 DAY), NULL, 50.00, 1, 2, NOW(), NOW()),
(2, 'BR2026083000020002', 1001, '张小明', 4, '活着', 2, DATE_SUB(NOW(), INTERVAL 20 DAY), DATE_SUB(NOW(), INTERVAL 6 DAY), DATE_SUB(NOW(), INTERVAL 6 DAY), 50.00, 2, NULL, NOW(), NOW()),
(3, 'BR2026082000030003', 1003, '王大力', 7, '明朝那些事儿', 2, DATE_SUB(NOW(), INTERVAL 90 DAY), DATE_SUB(NOW(), INTERVAL 76 DAY), DATE_SUB(NOW(), INTERVAL 3 DAY), 50.00, 2, NULL, NOW(), NOW()),
(4, 'BR2026091400040004', 1003, '王大力', 9, '三体', 1, DATE_SUB(NOW(), INTERVAL 5 DAY), DATE_ADD(NOW(), INTERVAL 9 DAY), NULL, 50.00, 1, 9, NOW(), NOW()),
(5, 'BR2026083000050005', 1001, '张小明', 11, '时间简史', 1, DATE_SUB(NOW(), INTERVAL 20 DAY), DATE_SUB(NOW(), INTERVAL 6 DAY), NULL, 50.00, 1, 11, NOW(), NOW());

-- 违约金（1003 逾期归还 7 号书：逾期 73 天 × 1 元/天 = 73 元；
-- 押金 50 元全部抵扣 → paid_amount=50，剩余 23 元挂账未支付；
-- 演示"押金抵扣 + 剩余挂账 + 支付违约金结清"链路）
INSERT INTO penalty_record (id, penalty_no, borrow_id, user_id, book_id, book_title, overdue_days, amount, paid_amount, status, paid_time, create_time, update_time) VALUES
(1, 'PE2026091600010001', 3, 1003, 7, '明朝那些事儿', 73, 73.00, 50.00, 1, NULL, DATE_SUB(NOW(), INTERVAL 3 DAY), DATE_SUB(NOW(), INTERVAL 3 DAY));

-- 支付流水（balance_after 与钱包余额轨迹严格一致，可完整对账）
INSERT INTO payment_record (id, payment_no, user_id, type, direction, amount, balance_after, biz_no, create_time, update_time, remark) VALUES
-- 1001：充值 300 → 办卡 -20 → 借 4 号书押金 -50 → 借 11 号书押金 -50 → 还 4 号书退押金 +50 → 借 2 号书押金 -50，余额 180
(1, 'P2026082600010001', 1001, 1, 1, 300.00, 300.00, 'P2026082600010001', DATE_SUB(NOW(), INTERVAL 20 DAY), DATE_SUB(NOW(), INTERVAL 20 DAY), NULL),
(2, 'P2026090100020002', 1001, 2, 2, 20.00, 280.00, 'LC20260901000001', DATE_SUB(NOW(), INTERVAL 15 DAY), DATE_SUB(NOW(), INTERVAL 15 DAY), NULL),
(3, 'P2026083000030003', 1001, 3, 2, 50.00, 230.00, 'BR2026083000020002', DATE_SUB(NOW(), INTERVAL 20 DAY), DATE_SUB(NOW(), INTERVAL 20 DAY), NULL),
(4, 'P2026083000040004', 1001, 3, 2, 50.00, 180.00, 'BR2026083000050005', DATE_SUB(NOW(), INTERVAL 20 DAY), DATE_SUB(NOW(), INTERVAL 20 DAY), NULL),
(5, 'P2026091000050005', 1001, 6, 1, 50.00, 230.00, 'BR2026083000020002', DATE_SUB(NOW(), INTERVAL 6 DAY), DATE_SUB(NOW(), INTERVAL 6 DAY), NULL),
(6, 'P2026091600060006', 1001, 3, 2, 50.00, 180.00, 'BR2026091600010001', DATE_SUB(NOW(), INTERVAL 3 DAY), DATE_SUB(NOW(), INTERVAL 3 DAY), NULL),
-- 1002：充值 50（未办卡，v4 凭身份证可借书），余额 50
(7, 'P2026090100070007', 1002, 1, 1, 50.00, 50.00, 'P2026090100070007', DATE_SUB(NOW(), INTERVAL 8 DAY), DATE_SUB(NOW(), INTERVAL 8 DAY), NULL),
-- 1003：充值 127.5 → 办卡 -20 → 借 7 号书押金 -50 → 借 9 号书押金 -50 → 还 7 号书押金抵扣违约金 -50，余额 7.5
(8, 'P2026061700080008', 1003, 1, 1, 127.50, 127.50, 'P2026061700080008', DATE_SUB(NOW(), INTERVAL 90 DAY), DATE_SUB(NOW(), INTERVAL 90 DAY), NULL),
(9, 'P2026061700090009', 1003, 2, 2, 20.00, 107.50, 'LC20260901000002', DATE_SUB(NOW(), INTERVAL 90 DAY), DATE_SUB(NOW(), INTERVAL 90 DAY), NULL),
(10, 'P2026061700100010', 1003, 3, 2, 50.00, 57.50, 'BR2026082000030003', DATE_SUB(NOW(), INTERVAL 90 DAY), DATE_SUB(NOW(), INTERVAL 90 DAY), NULL),
(11, 'P2026091400110011', 1003, 3, 2, 50.00, 7.50, 'BR2026091400040004', DATE_SUB(NOW(), INTERVAL 5 DAY), DATE_SUB(NOW(), INTERVAL 5 DAY), NULL),
(12, 'P2026091600120012', 1003, 4, 2, 50.00, 7.50, 'PE2026091600010001', DATE_SUB(NOW(), INTERVAL 3 DAY), DATE_SUB(NOW(), INTERVAL 3 DAY), '押金抵扣');
