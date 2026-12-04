# NiceNote 手机记账 APP 技术设计文档 v1.2

## 1. 架构总览

采用 Kotlin + Jetpack Compose + Room + Hilt 的现代 Android 单模块分层架构，逻辑上分为：

```
app
├─ presentation   Compose 页面、ViewModel、UI State
├─ domain         UseCase、领域模型、业务规则
└─ data           Room Entity/DAO、Repository、CSV、DataStore
```

数据流：Compose → ViewModel → UseCase → Repository → Room。写操作统一经 `TransactionManager` 在 Room `withTransaction` 中执行。

技术栈：

| 项 | 选型 |
|---|---|
| 语言 | Kotlin 2.2.20（K2 编译器；AGP 9 内置 Kotlin，KGP 版本由 buildscript classpath 锁定） |
| UI | Jetpack Compose + Material 3（Compose 编译器插件 2.2.20） |
| 导航 | Navigation Compose |
| 数据库 | Room 2.7.1，KSP 2.3.6 |
| DI | Hilt 2.59.2 |
| 异步 | Coroutines + Flow |
| 设置 | DataStore Preferences |
| 文件导出 | SAF `ACTION_CREATE_DOCUMENT` |
| 构建 | AGP 9.5.1 + Gradle 9.6.0 + JDK 17；targetSdk 37，compileSdk 37，minSdk 34 |

版本链详见 `version-matrix.md`，构建时严格按该文件锁定，不自行升级。当前使用 AGP 9 内置 Kotlin（默认启用），不应用 `org.jetbrains.kotlin.android` 插件；Compose 通过 `org.jetbrains.kotlin.plugin.compose` 2.2.20 编译。

## 2. 领域模型

### 2.1 账户 Account

```
Account
id: String
type: BANK_DEBIT | CASH | CREDIT | INVESTMENT
name: String
balanceCents: Long        // 借记卡/现金/投资现金余额；信用卡为当前欠款
creditLimitCents: Long?   // 信用卡额度
billingDay: Int?          // 1-28/月末规则
dueDay: Int?
enabled: Boolean
createdAt: Long
```

信用卡剩余额度不落库，查询时计算 `creditLimitCents - balanceCents`。

### 2.2 交易组 TransferGroup

```
TransferGroup
id: String                 // timestamp + 2位序号
timestampText: String      // yyyy-MM-dd-HH-mm-ss-ff
occurredAtEpoch: Long
semanticType: SemanticType
category: Category
subCategoryId: String?
projectId: String?
note: String
linkedGroupId: String?
```

`SemanticType` 枚举：

`INCOME, EXPENSE, TRANSFER, DEBT_LEND, DEBT_BORROW, DEBT_RECEIVE, DEBT_REPAY, CREDIT_CARD_REPAY, REFUND, INVEST_TRANSFER, INVEST_TRADE, ADJUSTMENT`

`DEBT_REPAY` 与 `CREDIT_CARD_REPAY` 严格区分：前者冲减 `Debt`，后者仅减少信用卡欠款，不生成债务记录。

### 2.3 分录 LedgerEntry

```
LedgerEntry
id: String
groupId: String
accountId: String
direction: DEBIT | CREDIT
amountCents: Long
balanceAfterCents: Long
occurredAtEpoch: Long   // 冗余，便于按账户查询
```

方向定义：`DEBIT` 表示资产增加或负债减少；`CREDIT` 表示资产减少或负债增加。信用卡消费为 CREDIT，欠款增加；信用卡还款为 DEBIT，欠款减少。

### 2.4 往来对象与债务

```
Counterparty
id, name, note, enabled

Debt
id
counterpartyId
direction: LEND | BORROW   // 我借出 / 我借入
principalCents
settledCents
dueDateEpoch: Long?
issueGroupId
status: OPEN | SETTLED
note
```

### 2.5 投资持仓与交易明细

```
InvestmentPosition
id
accountId
symbol
quantityMilli: Long      // 千分之一股，避免浮点与 TypeConverter
costCents: Long          // 当前持仓总成本（移动加权平均）
marketValueCents: Long   // 手动维护，不参与账户余额；未接行情前按成本维护
realizedPnlCents: Long
updatedAt: Long
```

```
InvestmentTrade
groupId: String          // 与交易组一一对应，group_id 即主键
accountId
symbol
side: BUY | SELL
quantityMilli: Long
unitPriceCents: Long
amountCents: Long
costBasisCents: Long     // 卖出成本（移动加权平均）
realizedPnlCents: Long   // 单笔已实现盈亏
occurredAtEpoch: Long
```

`investment_trades` 是投资交易的事实来源；`investment_positions` 是由明细在同一事务内
重算出的聚合缓存。修改/删除交易组时通过重放该标的的全部明细恢复持仓、成本与已实现盈亏。

v1 不接行情，市值可手动更新；投资透视单独展示。

## 3. 数据库设计

### 3.1 表清单

| 表 | 说明 |
|---|---|
| accounts | 账户 |
| transfer_groups | 交易组 |
| ledger_entries | 分录 |
| counterparties | 往来对象 |
| debts | 债权债务 |
| investment_positions | 投资持仓聚合缓存 |
| investment_trades | 投资交易明细（持仓回滚的事实来源） |
| sub_categories | 自定义类型 |
| projects | 自定义项目 |

设置项使用 DataStore Preferences，不建表。

### 3.2 关键建表字段

`accounts`：

```sql
CREATE TABLE accounts (
  id TEXT PRIMARY KEY,
  type TEXT NOT NULL,
  name TEXT NOT NULL,
  balance_cents INTEGER NOT NULL,
  credit_limit_cents INTEGER,
  billing_day INTEGER,
  due_day INTEGER,
  enabled INTEGER NOT NULL DEFAULT 1,
  created_at INTEGER NOT NULL
);
CREATE UNIQUE INDEX idx_account_name ON accounts(name) WHERE enabled = 1;
```

`transfer_groups`：

```sql
CREATE TABLE transfer_groups (
  id TEXT PRIMARY KEY,
  timestamp_text TEXT NOT NULL,
  occurred_at_epoch INTEGER NOT NULL,
  semantic_type TEXT NOT NULL,
  category TEXT NOT NULL,
  sub_category_id TEXT,
  project_id TEXT,
  note TEXT NOT NULL DEFAULT '',
  linked_group_id TEXT
);
CREATE INDEX idx_tg_time ON transfer_groups(occurred_at_epoch DESC);
CREATE INDEX idx_tg_type ON transfer_groups(semantic_type, occurred_at_epoch);
```

`ledger_entries`：

```sql
CREATE TABLE ledger_entries (
  id TEXT PRIMARY KEY,
  group_id TEXT NOT NULL,
  account_id TEXT NOT NULL,
  direction TEXT NOT NULL,
  amount_cents INTEGER NOT NULL,
  balance_after_cents INTEGER NOT NULL,
  occurred_at_epoch INTEGER NOT NULL,
  FOREIGN KEY(group_id) REFERENCES transfer_groups(id) ON DELETE CASCADE,
  FOREIGN KEY(account_id) REFERENCES accounts(id)
);
CREATE INDEX idx_entry_group ON ledger_entries(group_id);
CREATE INDEX idx_entry_account_time ON ledger_entries(account_id, occurred_at_epoch DESC);
```

`debts`：

```sql
CREATE TABLE debts (
  id TEXT PRIMARY KEY,
  counterparty_id TEXT NOT NULL,
  direction TEXT NOT NULL,
  principal_cents INTEGER NOT NULL,
  settled_cents INTEGER NOT NULL DEFAULT 0,
  due_date_epoch INTEGER,
  issue_group_id TEXT NOT NULL,
  status TEXT NOT NULL,
  note TEXT NOT NULL DEFAULT ''
);
CREATE INDEX idx_debt_status_due ON debts(status, due_date_epoch);
```

`investment_positions`（持仓聚合缓存）：

```sql
CREATE TABLE investment_positions (
  id TEXT PRIMARY KEY,
  account_id TEXT NOT NULL,
  symbol TEXT NOT NULL,
  quantity_milli INTEGER NOT NULL,
  cost_cents INTEGER NOT NULL,
  market_value_cents INTEGER NOT NULL,
  realized_pnl_cents INTEGER NOT NULL,
  updated_at INTEGER NOT NULL,
  FOREIGN KEY(account_id) REFERENCES accounts(id)
);
CREATE UNIQUE INDEX idx_position_account_symbol ON investment_positions(account_id, symbol);
```

`investment_trades`（投资交易明细，group_id 与交易组一一对应）：

```sql
CREATE TABLE investment_trades (
  group_id TEXT PRIMARY KEY,
  account_id TEXT NOT NULL,
  symbol TEXT NOT NULL,
  side TEXT NOT NULL,
  quantity_milli INTEGER NOT NULL,
  unit_price_cents INTEGER NOT NULL,
  amount_cents INTEGER NOT NULL,
  cost_basis_cents INTEGER NOT NULL,
  realized_pnl_cents INTEGER NOT NULL,
  occurred_at_epoch INTEGER NOT NULL,
  FOREIGN KEY(group_id) REFERENCES transfer_groups(id) ON DELETE CASCADE,
  FOREIGN KEY(account_id) REFERENCES accounts(id)
);
CREATE INDEX idx_trade_position ON investment_trades(account_id, symbol, occurred_at_epoch);
```

金额全部用 `Long` 分存储，避免浮点误差；UI 层格式化为两位小数。

## 4. 事务与余额一致性实现

### 4.1 写操作统一入口

```kotlin
suspend fun recordGroup(
  group: TransferGroup,
  entries: List<LedgerEntryDraft>,
  positionTrade: InvestmentTradeDraft? = null,
  // 债务切片接入后扩展 debtOps
) = db.withTransaction {
  validate(group, entries, positionTrade)
  // applyEntry 返回更新后的余额，用于填充对应分录的 balanceAfterCents
  // 必须先更新余额，再构造并插入分录，否则 balanceAfterCents 为旧值
  val applied = entries.map { e -> applyEntry(e) }
  groupDao.insert(group)
  entryDao.insertAll(applied.toEntities())
  positionTrade?.let {
    tradeDao.insert(it.toEntity(group))
    // 按该标的全部 investment_trades 明细重算 investment_positions
    recomputePosition(it.accountId, it.symbol)
  }
}
```

### 4.2 原子扣减 SQL

借记卡/现金支出：

```sql
UPDATE accounts
SET balance_cents = balance_cents - :amount
WHERE id = :accountId
  AND type IN ('BANK_DEBIT','CASH','INVESTMENT')
  AND balance_cents >= :amount;
```

受影响行数为 0 则抛 `InsufficientBalanceException`，事务回滚。

信用卡消费：

```sql
UPDATE accounts
SET balance_cents = balance_cents + :amount
WHERE id = :accountId
  AND type = 'CREDIT'
  AND balance_cents + :amount <= credit_limit_cents;
```

信用卡还款（`CREDIT_CARD_REPAY`）：

```sql
UPDATE accounts SET balance_cents = balance_cents - :amount
WHERE id = :creditId AND type='CREDIT' AND balance_cents >= :amount;

UPDATE accounts SET balance_cents = balance_cents - :amount
WHERE id = :payAccountId AND type IN ('BANK_DEBIT','CASH') AND balance_cents >= :amount;
```

两段均在同一事务，任一失败全回滚。

### 4.3 修改与删除

修改交易组：

1. 读取原交易组及分录。
2. 在事务中回滚原分录对账户的影响，并反向修复债务/持仓。
3. 校验新数据。
4. 写入新交易组与分录，删除旧交易组。
5. 更新关联 `linkedGroupId` 或提示冲突。

删除交易组同理，先反向应用分录，再级联删除分录和关联债务生成记录；若债务已发生后续收款，则禁止直接删除原借出交易组，提示先处理关联债务。

## 5. 关键流程

### 5.1 新增支出

1. ViewModel 校验金额 > 0、账户可用。
2. 生成交易组与一条 CREDIT 分录。
3. 事务内原子扣减账户余额。
4. 插入交易组、分录，写 `balanceAfterCents`。
5. 返回成功，主界面 Flow 自动刷新。

### 5.2 转账

事务内：

- 转出账户原子扣减，校验余额。
- 转入账户增加。
- 插入一个 `TRANSFER` 交易组和两条分录。
- 统计查询排除 `TRANSFER`。

### 5.3 借出与收款

借出：账户扣减 + 插入 `DEBT_LEND` 交易组 + 插入 `Debt(LEND, principal, settled=0)`。
收款：账户增加 + 插入 `DEBT_RECEIVE` 交易组 + `settled_cents += amount`，若 `settled >= principal` 则 `status=SETTLED`。

### 5.4 借入还款与信用卡还款

**借入还款 `DEBT_REPAY`**：付款账户 CREDIT 扣减；`debtOps` 冲减对应 `Debt(BORROW)` 的 `settledCents`，更新状态。

**信用卡还款 `CREDIT_CARD_REPAY`**：付款账户 CREDIT 扣减；信用卡账户 DEBIT 减少欠款。`debtOps` 为空，不生成债务记录。两类还款不得混用语义类型。

### 5.5 投资划转与投资交易

**投资划转 `INVEST_TRANSFER`**：转出账户 CREDIT 扣减，投资账户 DEBIT 增加现金；两条分录，总资产不变。

**投资交易 `INVEST_TRADE`**：

- 只生成**一条**与投资账户现金相关的分录：买入为 CREDIT（现金减少），卖出为 DEBIT（现金增加）。
- 交易明细写入 `investment_trades`，持仓数量、成本、已实现盈亏由明细重算后写入
  `investment_positions`，**不生成分录**。
- 卖出成本采用移动加权平均：卖出成本 = floor(当前持仓成本 × 卖出数量 / 当前持仓数量)，
  已实现盈亏 = 卖出金额 − 卖出成本。
- 买入时 `quantityMilli` 和单价必填，`amountCents = quantityMilli × 单价 / 1000` 由系统计算并作为分录金额，用户不可单独编辑金额。
- 卖出时同时更新 `realizedPnlCents`，不进入日常收支统计。
- 单价以“分”为单位（unitPriceCents: Long），amountCents = (quantityMilli * unitPriceCents) / 1000，采用向下取整到分；若用户期望的成交金额与系统计算结果不一致，以系统计算为准，买入金额不得超过投资账户现金余额。

### 5.6 余额调整 ADJUSTMENT

用户输入“调整后余额”，系统计算差额 = 目标余额 − 当前余额：

- 差额 > 0：生成一条 DEBIT 分录，`amountCents = 差额`，`balanceAfterCents = 目标余额`。
- 差额 < 0：生成一条 CREDIT 分录，`amountCents = |差额|`，`balanceAfterCents = 目标余额`。
- 差额 = 0：拒绝保存并提示无需调整。

`ADJUSTMENT` 仅用于对账，不计入收支统计。

## 6. 账户透视查询

- 总资产：`SUM(balance)` where type in 借记卡、现金、投资现金，加投资持仓市值。
- 总负债：信用卡 `balance` 之和 + 未结清借入债务 `principal - settled`。
- 月度收支：按 `transfer_groups.occurred_at_epoch` 过滤，`semantic_type IN (INCOME, EXPENSE, REFUND)`；退款以负支出处理。`TRANSFER`、`DEBT_*`、`CREDIT_CARD_REPAY`、`INVEST_*`、`ADJUSTMENT` 不计入收支。
- 类别统计：JOIN 分录与账户，按 category/subCategory 聚合。
- 单账户流水：按 `ledger_entries.account_id` 与时间倒序，JOIN 交易组展示语义。

## 7. CSV 导出设计

- 查询时间范围内交易组及其分录，按 `occurred_at_epoch ASC, group_id, entry_id` 排序。
- 每行一条分录。
- 通过 SAF `ACTION_CREATE_DOCUMENT` 获取目标 `Uri`，使用 `ContentResolver.openOutputStream(uri)` 写入；不使用 MediaStore 分支。
- 首行写 UTF-8 BOM：`\uFEFF`。
- 金额格式：`String.format(Locale.US, "%.2f", cents / 100.0)` 仅用于展示；计算仍用分。
- 文件名冲突由 SAF 处理。
- 导出完成提示行数；失败保留原文件不覆盖。

## 8. UI 导航

```
MainScreen
 ├─ RecordEditScreen(type?, groupId?)
 ├─ AccountsOverviewScreen
 │   ├─ AccountDetailScreen(accountId)
 │   └─ DebtListScreen
 └─ ExportScreen
```

记账页根据 `semanticType` 动态渲染字段，避免一次性展示无关输入。信用卡还款与借入还款在类型选择器中分别显示为“信用卡还款”和“还款”。

## 9. 兼容与适配

- targetSdk/compileSdk 37，minSdk 34；确认 Room、Compose、KSP 依赖支持 16KB 页大小。
- 文件导出使用 SAF，不申请 `MANAGE_EXTERNAL_STORAGE`。
- 小米 HyperOS 上测试 SAF 选择器、返回结果、后台进程被杀后的状态恢复。
- 时间选择器使用系统组件，处理时区与夏令时；存储 epoch + 展示文本双字段。
- 数据库 schema 导出，启用 Room Migration；v1 初始版本提供完整建表。

## 10. 测试计划

| 类型 | 用例 |
|---|---|
| 单元测试 | 金额格式化、语义类型校验、债务结清计算、CSV 行生成、投资金额计算。 |
| DAO/事务测试 | 余额不足回滚、信用卡超额回滚、转账双分录原子性、修改回滚、信用卡还款与借入还款分离。 |
| UI 测试 | 记账主路径、修改删除、透视筛选、导出流程。 |
| 兼容测试 | 小米17U、红米K80U，Android 17，深浅色，字体缩放。 |
| 性能测试 | 1 万交易组列表与导出。 |
| 数据一致性 | 随机生成 1000 笔操作后校验账户余额 = 初始 + 分录汇总。 |

## 11. 发布与后续扩展

- v1 发布前完成数据库一致性自检工具：扫描 `ledger_entries` 汇总与 `accounts.balance_cents` 是否一致。
- 后续扩展：多币种（账户增加 currency）、预算、周期记账、CSV 导入、应用锁、云备份。当前交易组+分录模型可直接支持多账户联动与报表扩展，无需推翻流水结构。

