-- ============================================================
-- 自动记账 App · 建库脚本 v0.2
-- 目标机型：vivo X200 / X300（OriginOS 5/6，Android 15/16）
-- 无信用卡 → 还款模型保留但不启用
-- 二级类目：启用
-- 分类兜底：不接 LLM（规则 + 历史学习两层）
-- ============================================================

PRAGMA journal_mode = WAL;
PRAGMA foreign_keys = ON;
PRAGMA synchronous = NORMAL;

-- ------------------------------------------------------------
-- 1. 类目（两级）
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS category (
    id                 TEXT PRIMARY KEY,          -- 一级: food  二级: food.cafe
    name               TEXT NOT NULL,
    parent_id          TEXT REFERENCES category(id) ON DELETE RESTRICT,
    level              INTEGER NOT NULL DEFAULT 1, -- 1=一级 2=二级
    icon               TEXT,
    sort               INTEGER NOT NULL DEFAULT 0,
    exclude_from_stats INTEGER NOT NULL DEFAULT 0  -- 1=不计入消费统计
);
CREATE INDEX IF NOT EXISTS idx_category_parent ON category(parent_id);

-- ------------------------------------------------------------
-- 2. 平台（App）
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS platform (
    id           TEXT PRIMARY KEY,
    name         TEXT NOT NULL,
    package_name TEXT,
    is_offline   INTEGER NOT NULL DEFAULT 0,
    sort         INTEGER NOT NULL DEFAULT 0
);

-- 商户名 → 平台 的别名规则（通知里没有 App 字段，只能反查）
CREATE TABLE IF NOT EXISTS platform_alias (
    id          TEXT PRIMARY KEY,
    pattern     TEXT NOT NULL,                     -- 关键词匹配 merchant_raw
    platform_id TEXT NOT NULL REFERENCES platform(id),
    priority    INTEGER NOT NULL DEFAULT 100       -- 小者优先
);
CREATE INDEX IF NOT EXISTS idx_alias_platform ON platform_alias(platform_id);

-- ------------------------------------------------------------
-- 3. 商户
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS merchant (
    id                  TEXT PRIMARY KEY,
    norm_name           TEXT NOT NULL UNIQUE,      -- 归一化：去门店号/空格/全角/城市前缀
    display_name        TEXT,
    platform_id         TEXT REFERENCES platform(id),
    default_category_id TEXT REFERENCES category(id),
    hit_count           INTEGER NOT NULL DEFAULT 0,
    created_at          INTEGER NOT NULL
);

-- ------------------------------------------------------------
-- 4. 账户
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS account (
    id     TEXT PRIMARY KEY,                       -- CMB-1234
    name   TEXT NOT NULL,                          -- 招商银行(1234)
    type   TEXT NOT NULL,                          -- DEBIT / ALIPAY / WECHAT
    last4  TEXT,
    sort   INTEGER NOT NULL DEFAULT 0
);

-- ------------------------------------------------------------
-- 5. 交易主表
--    符号约定：支出为正，退款为负，收入为正
--    统计口径：direction='EXPENSE' AND status<>'VOIDED' 求和即净额
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS txn (
    id            TEXT PRIMARY KEY,
    occurred_at   INTEGER NOT NULL,
    amount_cents  INTEGER NOT NULL,
    direction     TEXT NOT NULL,                   -- EXPENSE/INCOME/TRANSFER/REPAYMENT
    kind          TEXT NOT NULL,                   -- PURCHASE/REFUND/TRANSFER_OUT/
                                                   -- TRANSFER_IN/REPAY_OUT/REPAY_IN
    status        TEXT NOT NULL,                   -- CONFIRMED/PENDING/MERGED/VOIDED
    category_id   TEXT REFERENCES category(id),
    platform_id   TEXT REFERENCES platform(id),
    merchant_id   TEXT REFERENCES merchant(id),
    merchant_raw  TEXT,
    account_id    TEXT REFERENCES account(id),
    channel       TEXT NOT NULL,                   -- WECHAT/ALIPAY/BANK_SMS/BANK_PUSH/MANUAL
    group_id      TEXT NOT NULL,
    confidence    REAL NOT NULL DEFAULT 1.0,
    note          TEXT,
    created_at    INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_txn_time   ON txn(occurred_at);
CREATE INDEX IF NOT EXISTS idx_txn_cat    ON txn(category_id, occurred_at);
CREATE INDEX IF NOT EXISTS idx_txn_plat   ON txn(platform_id, occurred_at);
CREATE INDEX IF NOT EXISTS idx_txn_group  ON txn(group_id);
CREATE INDEX IF NOT EXISTS idx_txn_status ON txn(status, occurred_at);

-- ------------------------------------------------------------
-- 6. 交易关系（冲正 / 对冲 / 配对）
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS txn_link (
    id           TEXT PRIMARY KEY,
    from_txn_id  TEXT NOT NULL REFERENCES txn(id) ON DELETE CASCADE,
    to_txn_id    TEXT NOT NULL REFERENCES txn(id) ON DELETE CASCADE,
    link_type    TEXT NOT NULL,                    -- REFUND/REVERSAL/REPAYMENT/TRANSFER
    amount_cents INTEGER NOT NULL,                 -- 本次冲正金额（正数），支持部分退款
    created_at   INTEGER NOT NULL,
    CHECK (from_txn_id <> to_txn_id)
);
CREATE UNIQUE INDEX IF NOT EXISTS idx_link_pair ON txn_link(from_txn_id, to_txn_id, link_type);
CREATE INDEX IF NOT EXISTS idx_link_to ON txn_link(to_txn_id);

-- ------------------------------------------------------------
-- 7. 原始证据（只追加，可重放）
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS event (
    id           TEXT PRIMARY KEY,                 -- sha1(source|pkg|sender|title|body|分钟)
    source       TEXT NOT NULL,                    -- NOTIFICATION / SMS
    package_name TEXT,
    sender       TEXT,
    title        TEXT,
    body         TEXT,
    received_at  INTEGER NOT NULL,
    parsed       INTEGER NOT NULL DEFAULT 0,
    txn_id       TEXT REFERENCES txn(id) ON DELETE SET NULL
);
CREATE INDEX IF NOT EXISTS idx_event_time   ON event(received_at);
CREATE INDEX IF NOT EXISTS idx_event_parsed ON event(parsed, received_at);

-- ------------------------------------------------------------
-- 8. 解析规则（文本 → 候选交易）
--    ⚠️ 种子为空：必须 Day 5 按真机样本填写，不要凭想象写
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS parse_rule (
    id       TEXT PRIMARY KEY,
    channel  TEXT NOT NULL,                        -- WECHAT/ALIPAY/BANK_SMS/BANK_PUSH
    bank     TEXT,                                 -- CMB/ICBC/BOC（银行短信专用）
    priority INTEGER NOT NULL,
    regex    TEXT NOT NULL,                        -- 命名组 (?<amount>) (?<merchant>) (?<last4>)
    sample   TEXT,                                 -- 触发该规则的真实样本，便于回归
    enabled  INTEGER NOT NULL DEFAULT 1
);
CREATE INDEX IF NOT EXISTS idx_parse_channel ON parse_rule(channel, priority);

-- ------------------------------------------------------------
-- 9. 关键词 → 类目
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS keyword_rule (
    id          TEXT PRIMARY KEY,
    pattern     TEXT NOT NULL,
    category_id TEXT NOT NULL REFERENCES category(id),
    source      TEXT NOT NULL,                     -- BUILTIN / LEARNED / MANUAL
    priority    INTEGER NOT NULL DEFAULT 100,
    hit_count   INTEGER NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_kw_priority ON keyword_rule(priority);

-- ------------------------------------------------------------
-- 视图：消费净额（退款已自动冲抵）
-- ------------------------------------------------------------
CREATE VIEW IF NOT EXISTS v_expense AS
SELECT t.*, c.name AS category_name, c.parent_id AS category_parent,
       p.name AS platform_name
FROM txn t
LEFT JOIN category c ON c.id = t.category_id
LEFT JOIN platform p ON p.id = t.platform_id
WHERE t.direction = 'EXPENSE' AND t.status <> 'VOIDED';

-- ============================================================
-- 种子数据
-- ============================================================

-- ---------- 一级类目 ----------
INSERT OR IGNORE INTO category (id,name,parent_id,level,sort,exclude_from_stats) VALUES
('food','餐饮',NULL,1,10,0),
('transport','交通',NULL,1,20,0),
('shopping','购物',NULL,1,30,0),
('daily','日用',NULL,1,40,0),
('housing','居住',NULL,1,50,0),
('telecom','通讯',NULL,1,60,0),
('medical','医疗',NULL,1,70,0),
('entertainment','娱乐',NULL,1,80,0),
('education','教育',NULL,1,90,0),
('social','人情',NULL,1,100,0),
('repayment','还款',NULL,1,110,1),
('transfer','转账',NULL,1,120,1),
('other','其他',NULL,1,130,0);

-- ---------- 收入一级类目 ----------
-- 收入分类与支出分类完全隔离，编辑收入账目时只展示 income.*
INSERT OR IGNORE INTO category (id,name,parent_id,level,sort,exclude_from_stats) VALUES
('income','收入',NULL,1,140,0);

-- ---------- 二级类目 ----------
INSERT OR IGNORE INTO category (id,name,parent_id,level,sort) VALUES
('food.meal','正餐','food',2,1),
('food.fastfood','快餐','food',2,2),
('food.cafe','咖啡奶茶','food',2,3),
('food.takeout','外卖','food',2,4),
('food.snack','零食酒水','food',2,5),
('food.gathering','聚餐','food',2,6),

('transport.taxi','打车','transport',2,1),
('transport.public','公共交通','transport',2,2),
('transport.fuel','加油','transport',2,3),
('transport.parking','停车','transport',2,4),
('transport.travel','火车飞机','transport',2,5),
('transport.bike','共享单车','transport',2,6),

('shopping.clothes','服饰鞋包','shopping',2,1),
('shopping.digital','数码电器','shopping',2,2),
('shopping.beauty','美妆个护','shopping',2,3),
('shopping.home','家居','shopping',2,4),
('shopping.baby','母婴','shopping',2,5),
('shopping.books','图书文具','shopping',2,6),
('shopping.misc','其他购物','shopping',2,9),

('daily.supermarket','超市便利店','daily',2,1),
('daily.goods','日用百货','daily',2,2),
('daily.cleaning','清洁用品','daily',2,3),

('housing.rent','房租','housing',2,1),
('housing.property','物业','housing',2,2),
('housing.utility','水电燃气','housing',2,3),
('housing.repair','维修','housing',2,4),

('telecom.phone','话费','telecom',2,1),
('telecom.broadband','宽带','telecom',2,2),
('telecom.subscription','会员订阅','telecom',2,3),

('medical.clinic','门诊购药','medical',2,1),
('medical.checkup','体检','medical',2,2),
('medical.insurance','保险','medical',2,3),

('entertainment.movie','电影演出','entertainment',2,1),
('entertainment.game','游戏','entertainment',2,2),
('entertainment.trip','旅游','entertainment',2,3),
('entertainment.sport','运动健身','entertainment',2,4),
('entertainment.bar','KTV酒吧','entertainment',2,5),

('education.tuition','学费培训','education',2,1),
('education.course','书籍课程','education',2,2),
('education.exam','考试','education',2,3),

('social.redpacket','红包','social',2,1),
('social.gift','礼金','social',2,2),
('social.treat','请客','social',2,3),
('social.donate','捐赠','social',2,4),

('repayment.mortgage','房贷','repayment',2,1),
('repayment.carloan','车贷','repayment',2,2),
('repayment.other','其他还款','repayment',2,3),

('transfer.out','转出','transfer',2,1),
('transfer.in','转入','transfer',2,2),

('other.uncategorized','未分类','other',2,1),
('other.fee','手续费','other',2,2);

-- ---------- 收入二级类目 ----------
INSERT OR IGNORE INTO category (id,name,parent_id,level,sort,exclude_from_stats) VALUES
('income.salary','工资','income',2,1,0),
('income.redpacket','红包','income',2,2,0),
('income.bonus','奖金','income',2,3,0),
('income.reimbursement','报销','income',2,4,0),
('income.investment','投资理财','income',2,5,0),
('income.other','其他收入','income',2,6,0);

-- ---------- 平台 ----------
INSERT OR IGNORE INTO platform (id,name,package_name,is_offline,sort) VALUES
('taobao','淘宝','com.taobao.taobao',0,10),
('tmall','天猫','com.tmall.wireless',0,11),
('jd','京东','com.jingdong.app.mall',0,20),
('pdd','拼多多','com.xunmeng.pinduoduo',0,30),
('meituan','美团','com.sankuai.meituan',0,40),
('eleme','饿了么','me.ele',0,41),
('douyin','抖音','com.ss.android.ugc.aweme',0,50),
('didi','滴滴','com.sdu.didi.psnger',0,60),
('offline','线下',NULL,1,90),
('unknown','未知',NULL,0,99);

-- ---------- 平台别名（商户名包含即命中） ----------
INSERT OR IGNORE INTO platform_alias (id,pattern,platform_id,priority) VALUES
('pa_taobao_1','淘宝','taobao',10),
('pa_taobao_2','淘宝网','taobao',5),
('pa_tmall_1','天猫','tmall',5),
('pa_jd_1','京东','jd',10),
('pa_jd_2','京东商城','jd',5),
('pa_jd_3','京东支付','jd',5),
('pa_pdd_1','拼多多','pdd',10),
('pa_pdd_2','寻梦','pdd',20),
('pa_mt_1','美团','meituan',10),
('pa_mt_2','三快在线','meituan',20),
('pa_mt_3','美团外卖','meituan',5),
('pa_ele_1','饿了么','eleme',10),
('pa_ele_2','拉扎斯','eleme',20),
('pa_dy_1','抖音','douyin',10),
('pa_dy_2','字节跳动','douyin',20),
('pa_dd_1','滴滴','didi',10),
('pa_dd_2','小桔科技','didi',20),
('pa_dd_3','滴滴出行','didi',5);

-- ---------- 关键词 → 类目（BUILTIN） ----------
INSERT OR IGNORE INTO keyword_rule (id,pattern,category_id,source,priority) VALUES
-- 餐饮
('kr01','星巴克','food.cafe','BUILTIN',50),
('kr02','瑞幸','food.cafe','BUILTIN',50),
('kr03','luckin','food.cafe','BUILTIN',50),
('kr04','喜茶','food.cafe','BUILTIN',50),
('kr05','奈雪','food.cafe','BUILTIN',50),
('kr06','蜜雪冰城','food.cafe','BUILTIN',50),
('kr07','茶百道','food.cafe','BUILTIN',50),
('kr08','古茗','food.cafe','BUILTIN',50),
('kr09','霸王茶姬','food.cafe','BUILTIN',50),
('kr10','库迪','food.cafe','BUILTIN',50),
('kr11','麦当劳','food.fastfood','BUILTIN',50),
('kr12','肯德基','food.fastfood','BUILTIN',50),
('kr13','KFC','food.fastfood','BUILTIN',50),
('kr14','汉堡王','food.fastfood','BUILTIN',50),
('kr15','华莱士','food.fastfood','BUILTIN',50),
('kr16','必胜客','food.meal','BUILTIN',50),
('kr17','海底捞','food.meal','BUILTIN',50),
('kr18','西贝','food.meal','BUILTIN',50),
('kr19','外婆家','food.meal','BUILTIN',50),
('kr20','太二','food.meal','BUILTIN',50),
('kr21','外卖','food.takeout','BUILTIN',80),
('kr22','饿了么','food.takeout','BUILTIN',60),
('kr23','美团外卖','food.takeout','BUILTIN',60),
('kr24','叮咚买菜','food.snack','BUILTIN',60),
('kr25','每日优鲜','food.snack','BUILTIN',60),
-- 交通
('kr30','滴滴','transport.taxi','BUILTIN',60),
('kr31','高德打车','transport.taxi','BUILTIN',50),
('kr32','曹操出行','transport.taxi','BUILTIN',50),
('kr33','T3出行','transport.taxi','BUILTIN',50),
('kr34','首汽约车','transport.taxi','BUILTIN',50),
('kr35','地铁','transport.public','BUILTIN',70),
('kr36','公交','transport.public','BUILTIN',70),
('kr37','一卡通','transport.public','BUILTIN',70),
('kr38','12306','transport.travel','BUILTIN',50),
('kr39','铁路','transport.travel','BUILTIN',60),
('kr40','携程','transport.travel','BUILTIN',50),
('kr41','去哪儿','transport.travel','BUILTIN',50),
('kr42','飞猪','transport.travel','BUILTIN',50),
('kr43','中国石化','transport.fuel','BUILTIN',50),
('kr44','中国石油','transport.fuel','BUILTIN',50),
('kr45','加油','transport.fuel','BUILTIN',70),
('kr46','停车','transport.parking','BUILTIN',70),
('kr47','哈啰','transport.bike','BUILTIN',50),
('kr48','美团单车','transport.bike','BUILTIN',50),
('kr49','青桔','transport.bike','BUILTIN',50),
-- 购物
('kr50','淘宝','shopping.misc','BUILTIN',90),
('kr51','天猫','shopping.misc','BUILTIN',90),
('kr52','京东','shopping.misc','BUILTIN',90),
('kr53','拼多多','shopping.misc','BUILTIN',90),
('kr54','唯品会','shopping.clothes','BUILTIN',60),
('kr55','优衣库','shopping.clothes','BUILTIN',50),
('kr56','耐克','shopping.clothes','BUILTIN',50),
('kr57','阿迪达斯','shopping.clothes','BUILTIN',50),
('kr58','得物','shopping.clothes','BUILTIN',50),
('kr59','小米','shopping.digital','BUILTIN',60),
('kr60','华为','shopping.digital','BUILTIN',60),
('kr61','Apple','shopping.digital','BUILTIN',60),
('kr62','苏宁','shopping.digital','BUILTIN',50),
('kr63','京东家电','shopping.digital','BUILTIN',50),
('kr64','屈臣氏','shopping.beauty','BUILTIN',50),
('kr65','丝芙兰','shopping.beauty','BUILTIN',50),
('kr66','名创优品','shopping.home','BUILTIN',50),
('kr67','宜家','shopping.home','BUILTIN',50),
('kr68','无印良品','shopping.home','BUILTIN',50),
('kr69','孩子王','shopping.baby','BUILTIN',50),
('kr70','巴拉巴拉','shopping.baby','BUILTIN',50),
('kr71','当当','shopping.books','BUILTIN',50),
('kr72','新华书店','shopping.books','BUILTIN',50),
-- 日用
('kr80','盒马','daily.supermarket','BUILTIN',50),
('kr81','永辉','daily.supermarket','BUILTIN',50),
('kr82','沃尔玛','daily.supermarket','BUILTIN',50),
('kr83','家乐福','daily.supermarket','BUILTIN',50),
('kr84','华润万家','daily.supermarket','BUILTIN',50),
('kr85','便利蜂','daily.supermarket','BUILTIN',50),
('kr86','7-11','daily.supermarket','BUILTIN',50),
('kr87','全家','daily.supermarket','BUILTIN',50),
('kr88','罗森','daily.supermarket','BUILTIN',50),
('kr89','大润发','daily.supermarket','BUILTIN',50),
('kr90','物美','daily.supermarket','BUILTIN',50),
-- 居住
('kr95','房租','housing.rent','BUILTIN',50),
('kr96','物业','housing.property','BUILTIN',60),
('kr97','电费','housing.utility','BUILTIN',50),
('kr98','水费','housing.utility','BUILTIN',50),
('kr99','燃气','housing.utility','BUILTIN',50),
('kr100','国家电网','housing.utility','BUILTIN',50),
-- 通讯
('kr105','中国移动','telecom.phone','BUILTIN',50),
('kr106','中国联通','telecom.phone','BUILTIN',50),
('kr107','中国电信','telecom.phone','BUILTIN',50),
('kr108','话费','telecom.phone','BUILTIN',70),
('kr109','宽带','telecom.broadband','BUILTIN',60),
('kr110','腾讯视频','telecom.subscription','BUILTIN',50),
('kr111','爱奇艺','telecom.subscription','BUILTIN',50),
('kr112','优酷','telecom.subscription','BUILTIN',50),
('kr113','哔哩哔哩','telecom.subscription','BUILTIN',50),
('kr114','网易云音乐','telecom.subscription','BUILTIN',50),
('kr115','QQ音乐','telecom.subscription','BUILTIN',50),
('kr116','百度网盘','telecom.subscription','BUILTIN',50),
('kr117','会员','telecom.subscription','BUILTIN',90),
-- 医疗
('kr120','医院','medical.clinic','BUILTIN',60),
('kr121','药房','medical.clinic','BUILTIN',60),
('kr122','大参林','medical.clinic','BUILTIN',50),
('kr123','老百姓大药房','medical.clinic','BUILTIN',50),
('kr124','益丰','medical.clinic','BUILTIN',50),
('kr125','体检','medical.checkup','BUILTIN',60),
('kr126','平安保险','medical.insurance','BUILTIN',50),
('kr127','众安','medical.insurance','BUILTIN',50),
-- 娱乐
('kr130','电影','entertainment.movie','BUILTIN',70),
('kr131','万达影城','entertainment.movie','BUILTIN',50),
('kr132','猫眼','entertainment.movie','BUILTIN',50),
('kr133','淘票票','entertainment.movie','BUILTIN',50),
('kr134','Steam','entertainment.game','BUILTIN',50),
('kr135','米哈游','entertainment.game','BUILTIN',50),
('kr136','网易游戏','entertainment.game','BUILTIN',50),
('kr137','健身房','entertainment.sport','BUILTIN',60),
('kr138','乐刻','entertainment.sport','BUILTIN',50),
('kr139','超级猩猩','entertainment.sport','BUILTIN',50),
('kr140','携程旅游','entertainment.trip','BUILTIN',50),
('kr141','马蜂窝','entertainment.trip','BUILTIN',50),
('kr142','KTV','entertainment.bar','BUILTIN',60),
('kr143','酒吧','entertainment.bar','BUILTIN',60),
-- 教育
('kr150','新东方','education.tuition','BUILTIN',50),
('kr151','学而思','education.tuition','BUILTIN',50),
('kr152','学费','education.tuition','BUILTIN',60),
('kr153','得到','education.course','BUILTIN',50),
('kr154','混沌','education.course','BUILTIN',50),
('kr155','考试','education.exam','BUILTIN',70),
-- 人情
('kr160','红包','social.redpacket','BUILTIN',60),
('kr161','礼金','social.gift','BUILTIN',60),
('kr162','捐款','social.donate','BUILTIN',60),
('kr163','水滴筹','social.donate','BUILTIN',50),
-- 其他
('kr170','手续费','other.fee','BUILTIN',60),
('kr171','提现','other.fee','BUILTIN',60);

-- ---------- 解析规则：占位，Day 5 按真机样本填充 ----------
-- 下面两条仅示范命名组写法，正式使用前必须用真实样本校准。
-- INSERT INTO parse_rule (id,channel,bank,priority,regex,sample) VALUES
-- ('pr_cmb_1','BANK_SMS','CMB',100,
--  '【招商银行】您账户(?<last4>\d{4})于(?<month>\d{1,2})月(?<day>\d{1,2})日(?<hour>\d{1,2}):(?<minute>\d{2})在(?<merchant>.+?)消费人民币(?<amount>[\d,]+\.\d{2})元',
--  '【招商银行】您账户1234于11月23日15:04在星巴克消费人民币23.00元'),

-- ---------- 账户（按实际卡号尾号填写） ----------
-- INSERT OR IGNORE INTO account (id,name,type,last4,sort) VALUES
-- ('CMB-1234','招商银行(1234)','DEBIT','1234',10),
-- ('ICBC-5678','工商银行(5678)','DEBIT','5678',20),
-- ('BOC-9012','中国银行(9012)','DEBIT','9012',30);
