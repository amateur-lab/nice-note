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
| 文件导出/导入 | SAF `ACTION_CREATE_DOCUMENT` / `ACTION_OPEN_DOCUMENT` |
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
billingDay: Int?          // 1-28
dueDay: Int?              // 1-28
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

`INVEST_TRANSFER` 为历史值：投资划转已合并为普通 `TRANSFER`，仅用于读取旧数据与旧备份；新记录不再写入该类型，旧记录按“转账”展示，编辑保存后迁移为 `TRANSFER`。`Category` 枚举同样保留历史值 `INVEST_TRANSFER`。`TRANSFER` 两端均不能是信用卡，可包含投资账户。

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

`ADJUSTMENT` 分录的 `balanceAfterCents` 保存该次调整的逻辑目标余额（信用卡为调整后欠款），
而不是历史调整被再次编辑时叠加后续交易后的当前余额；账户当前值始终以 `accounts.balance_cents` 为准。

### 2.4 往来对象与债务

```
Counterparty
id, name, note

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

### 2.5 投资交易

投资账户只记录现金余额；投资账户的转入/转出使用普通 `TRANSFER`，投资买卖不维护标的、数量、成本或盈亏。`INVEST_TRADE` 交易组只生成一条投资账户现金分录：

- 买入：`CREDIT`，现金减少；
- 卖出：`DEBIT`，现金增加。

买卖方向可由分录方向还原（`CREDIT` = 买入，`DEBIT` = 卖出）。主界面最近记录据此显示“投资买入/投资卖出”，买入金额带负号、卖出金额带正号。修改/删除与普通收支一样，走通用交易组回滚逻辑，不重算任何持仓。

## 3. 数据库设计

### 3.1 表清单

| 表 | 说明 |
|---|---|
| accounts | 账户 |
| transfer_groups | 交易组 |
| ledger_entries | 分录 |
| counterparties | 往来对象 |
| debts | 债权债务 |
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
  enabled INTEGER NOT NULL,
  created_at INTEGER NOT NULL
);
```

账户名称在未停用账户中唯一（BR-01）由 `AccountRepositoryImpl` 在 `withTransaction` 内先查重后写入保证；数据库层不建部分唯一索引。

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
CREATE INDEX idx_tg_time ON transfer_groups(occurred_at_epoch);
CREATE INDEX idx_tg_type ON transfer_groups(semantic_type, occurred_at_epoch);
```

`sub_categories`（v4 新增，FR-05 自定义分类）：

```sql
CREATE TABLE sub_categories (
  id TEXT PRIMARY KEY,
  name TEXT NOT NULL,
  type TEXT NOT NULL,          -- INCOME | EXPENSE
  enabled INTEGER NOT NULL DEFAULT 1
);
CREATE INDEX idx_sub_category_type_enabled ON sub_categories(type, enabled);
```

`projects`（v4 新增，FR-05 自定义小类）：

```sql
CREATE TABLE projects (
  id TEXT PRIMARY KEY,
  name TEXT NOT NULL,
  sub_category_id TEXT NOT NULL,
  enabled INTEGER NOT NULL DEFAULT 1,
  FOREIGN KEY(sub_category_id) REFERENCES sub_categories(id)
);
CREATE INDEX idx_project_sub_category ON projects(sub_category_id);
```

数据库当前版本为 4。迁移 3→4 新建 `sub_categories`、`projects` 并补种历史默认分类/小类：
分类 id 沿用 `food/transport/shopping/other_expense/salary/bonus/other_income`，
保证历史 `transfer_groups.sub_category_id` 升级后仍可解析名称；该迁移行为保持不变。
首次安装由应用启动时读取 DataStore 标记 `has_seeded_default_data`：未补种时在 Room
`withTransaction` 内按“分类→小类”顺序写入最终定稿版默认数据，并按名称查重；
补种成功后写入标记，之后删除全部分类/细项也不会在冷启动时重复补种。已有账本
（分类/细项表非空）仅补写标记，不追加默认数据。
停用分类/小类只影响记账表单可选范围，历史记录继续展示。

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
CREATE INDEX idx_entry_account_time ON ledger_entries(account_id, occurred_at_epoch);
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
  note TEXT NOT NULL DEFAULT '',
  FOREIGN KEY(counterparty_id) REFERENCES counterparties(id)
);
CREATE INDEX idx_debt_counterparty ON debts(counterparty_id);
CREATE UNIQUE INDEX idx_debt_issue_group ON debts(issue_group_id);
CREATE INDEX idx_debt_status_due ON debts(status, due_date_epoch);
```

金额全部用 `Long` 分存储，避免浮点误差；UI 层格式化为两位小数。

## 4. 事务与余额一致性实现

### 4.1 写操作统一入口

```kotlin
suspend fun recordGroup(
  group: TransferGroup,
  entries: List<LedgerEntryDraft>,
  debtInput: DebtInput? = null,
  adjustmentInput: AdjustmentInput? = null,
) = db.withTransaction {
  val effectiveEntries = if (group.semanticType == ADJUSTMENT) {
    listOf(buildAdjustmentEntry(group, entries, adjustmentInput))
  } else {
    entries
  }
  validate(group, effectiveEntries, debtInput)
  // applyEntry 返回更新后的余额，用于填充对应分录的 balanceAfterCents
  // 必须先更新余额，再构造并插入分录，否则 balanceAfterCents 为旧值
  val applied = effectiveEntries.map { e -> applyEntry(e) }
  groupDao.insert(group)
  entryDao.insertAll(applied.toEntities())
  applyNewDebt(group, effectiveEntries, debtInput)
}
```

### 4.2 原子扣减 SQL

资产账户扣减（借记卡/现金/投资）：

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
WHERE id = :payAccountId AND type IN ('BANK_DEBIT','CASH','INVESTMENT') AND balance_cents >= :amount;
```

付款账户扣减复用资产账户守卫；界面层信用卡还款只提供借记卡与现金账户。

两段均在同一事务，任一失败全回滚。

### 4.3 修改与删除

修改交易组：

1. 读取原交易组及分录。
2. 在事务中回滚原分录对账户的影响，并反向修复债务。
3. 校验新数据。
4. 写入新交易组与分录，删除旧交易组。
5. 按新类型重建关联：收款/还款重新指向所选债务，退款可重新选择原支出，其他类型清除旧关联；不回写其他交易组的反向链接。

删除交易组同理，先反向应用分录，再级联删除分录和关联债务生成记录；若债务已发生后续收款，则禁止直接删除原借出交易组，提示先处理关联债务。退款/报销的 `linkedGroupId` 是弱引用（无外键）：删除原支出交易组不级联、不校验、不阻断，退款记录保留并继续按负支出统计。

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

**借入还款 `DEBT_REPAY`**：付款账户 CREDIT 扣减；事务内冲减对应 `Debt(BORROW)` 的 `settledCents`，更新状态。

**信用卡还款 `CREDIT_CARD_REPAY`**：付款账户 CREDIT 扣减；信用卡账户 DEBIT 减少欠款。不生成债务记录。两类还款不得混用语义类型。

### 5.5 投资账户转账与投资交易

**投资账户转入/转出（`TRANSFER`）**：转出账户 CREDIT 扣减，转入账户 DEBIT 增加现金；两条分录，同事务，总资产不变。两端都不能是信用卡，可包含投资账户；新记录不再写入 `INVEST_TRANSFER`。历史 `INVEST_TRANSFER` 交易组按 `TRANSFER` 读取与展示，编辑保存后由 `UpdateRecordUseCase` 归一化为 `TRANSFER` 并按转账重建分录。

**投资交易 `INVEST_TRADE`**：

- 只生成**一条**与投资账户现金相关的分录：买入为 CREDIT（现金减少），卖出为 DEBIT（现金增加）。
- 用户直接输入金额，不维护标的、数量、单价、成本或盈亏；买入金额不得超过投资账户现金余额。
- 修改/删除时由通用交易组回滚逻辑逆向应用分录，不重算任何持仓。
- 不计入日常收支统计。

### 5.6 余额调整 ADJUSTMENT

用户输入“调整后余额”，系统计算差额 = 目标余额 − 当前余额。调整适用于借记卡、现金、投资账户与信用卡：

- 资产账户差额 > 0：生成一条 DEBIT 分录，`amountCents = 差额`，`balanceAfterCents = 目标余额`。
- 资产账户差额 < 0：生成一条 CREDIT 分录，`amountCents = |差额|`，`balanceAfterCents = 目标余额`。
- 信用卡的 `balanceCents` 表示欠款：目标欠款增加生成 CREDIT，减少生成 DEBIT；调整后欠款不得超过额度。
- 差额 = 0：拒绝保存并提示无需调整。

修改历史余额调整时，以原调整分录的目标余额与写入前余额推导基准，新差额只改变
“目标的变化量”，保留调整之后其他交易的净影响；同一账户内使用原基准，换账户则
按新账户当前余额重新对账。

`ADJUSTMENT` 仅用于对账，不计入收支统计。

## 6. 账户透视查询

- 总资产：`SUM(balance)` where type in 借记卡、现金、投资账户现金；当前快照，不随收支或投资统计区间变化。
- 总负债：信用卡 `balance` 之和 + 未结清借入债务 `principal - settled`；当前快照。
- 收支统计区间：收支卡片右上角选择本月/本年/至今/自定义（DateRangePicker），仅作用于收支与类别；区间为 start（含）至 end（不含）。本月/本年为当前自然月/自然年，至今为全部历史至当前时刻，自定义按自然日包含首尾。
- 投资统计区间：投资透视卡片右上角独立选择本月/本年/至今/自定义（DateRangePicker），仅作用于期间转入/转出与买入/卖出；区间口径同收支区间。两个区间互不影响，总投资资产仍为当前快照。
- 区间收支：按 `transfer_groups.occurred_at_epoch` 过滤，`semantic_type IN (INCOME, EXPENSE, REFUND)`；退款以负支出处理，按退款自身发生时间计入区间，不回溯原支出期间（可能为负支出）。`TRANSFER`、`DEBT_*`、`CREDIT_CARD_REPAY`、`INVEST_*`、`ADJUSTMENT` 不计入收支。
- 投资透视：所有 `INVESTMENT` 账户 `balance` 合计为总投资资产（快照）；在投资统计区间内，涉及 `INVESTMENT` 账户的 `TRANSFER`（兼容历史 `INVEST_TRANSFER`）分录，`DEBIT` 合计为期间转入、`CREDIT` 合计为期间转出；`INVEST_TRADE` 分录 `CREDIT` 合计为期间买入、`DEBIT` 合计为期间卖出。
- 类别统计：在收支统计区间内分别聚合 `EXPENSE` 与 `INCOME` 分录，按 subCategory 计算支出/收入占比；界面用支出/收入 Tab 切换，两个 Tab 共用同一收支区间。退款不进入类别占比，只冲减区间支出合计。
- 单账户流水：按 `ledger_entries.account_id` 与时间倒序，JOIN 交易组展示语义。

## 7. CSV v2 备份设计

### 7.1 文件格式

- 单文件 CSV，UTF-8 带 BOM（`\uFEFF`），CRLF 换行；字段按 RFC 4180 转义。
- 首行固定表头，`record_type` 区分记录类型；未使用的列留空。
- 金额列以两位小数文本输出（如 `123.45`），底层仍为 Long 分，使用 BigDecimal 精确换算。
- `*_epoch` 列为 epoch 毫秒整数。

表头：

```
record_type,format_version,exported_at_epoch,is_partial,id,name,type,enabled,
balance,credit_limit,billing_day,due_day,created_at_epoch,parent_id,
sub_category_id,project_id,group_id,account_id,timestamp_text,occurred_at_epoch,
semantic_type,category,direction,amount,settled,balance_after,note,
linked_group_id,due_date_epoch,status
```

记录类型：

| record_type | 列语义 |
|---|---|
| META | `format_version=2`、`exported_at_epoch`、`is_partial` |
| ACCOUNT | `id,name,type,enabled,balance,credit_limit,billing_day,due_day,created_at_epoch` |
| SUB_CATEGORY | `id,name,type,enabled` |
| PROJECT | `id,name,parent_id(=sub_category_id),enabled` |
| COUNTERPARTY | `id,name,note` |
| GROUP | `id,sub_category_id,project_id,timestamp_text,occurred_at_epoch,semantic_type,category,note,linked_group_id` |
| ENTRY | `group_id,account_id,direction,amount,balance_after` |
| DEBT | `id,parent_id(=counterparty_id),direction,amount(=principal),settled,group_id(=issue_group_id),due_date_epoch,status,note` |

### 7.2 导出

- 账户、分类、项目、往来对象、债务取当前全量快照；交易组与分录按交易组时间过滤，排序 `occurred_at_epoch ASC, group_id, entry_id`。
- “全部”范围 `is_partial=false`，可恢复；“本月/自定义”范围 `is_partial=true`，仅用于查看分析，导入端拒绝。
- GROUP 行由分录投影按 `group_id` 去重生成；应用保证每个交易组至少有一条分录。
- 导出在单个 Room 读事务中取快照，保证账户余额与分录来自一致状态。
- 通过 SAF `ACTION_CREATE_DOCUMENT` 获取目标 `Uri`，使用 `ContentResolver.openOutputStream(uri, "wt")` 写入；不使用 MediaStore 分支。
- 先查询并组装完整 CSV，再打开目标文件写入；文件名冲突由 SAF 处理。
- 导出完成提示分录行数。

### 7.3 导入恢复

- 仅接受 v2 完整备份：表头必须匹配，`META.format_version=2`，`is_partial=false`；旧版 v1 CSV 与部分备份直接拒绝。
- 解析阶段校验：字段数、枚举、金额/整数格式、重复 id；启用账户名称唯一；分类按类型、项目按所属分类唯一；项目归属分类；交易组/分录/债务引用；交易组分录形状；信用卡额度与账期（账单日/还款日 1-28）；债务方向与借出/借入交易组匹配；债务状态与已结清金额一致。
- 历史 `INVEST_TRANSFER` 交易组接受为两条分录的转账形状并原样恢复；编辑保存后迁移为 `TRANSFER`。
- 退款 `linked_group_id` 为弱引用，导入时不要求指向存在的交易组（原支出可能已删除）；收款/还款的 `linked_group_id` 必须指向存在的债务且方向匹配。
- 信用卡欠款按快照恢复；早期备份中欠款超过额度的不据此拒绝，但额度与账期仍需合法。
- 导入要求当前没有交易组、分录或债务；在单个 Room 事务内先清空账户、分类、项目、往来对象，再按 ACCOUNT → SUB_CATEGORY → PROJECT → COUNTERPARTY → GROUP → ENTRY → DEBT 顺序写入。
- 账户余额、信用卡额度/账期、账户启用状态、空账户、停用或未引用的分类/项目、债务本金/已结清/状态均按快照原样恢复，不重算余额、不重放债务。
- 任意校验或写入失败整笔回滚；文件读取与解析在事务外进行。

## 8. UI 导航

```
MainScreen（记账 Tab）
 ├─ RecordEditDialog(groupId?)
 ├─ CategoryManagementScreen
 ├─ AccountsOverviewScreen（账户透视 Tab）
 │   ├─ AccountDetailScreen(accountId)
 │   └─ DebtListScreen(direction?)
 └─ ExportScreen（导出备份 Tab）
```

记账/修改为弹窗；底部导航只在三个主 Tab 显示账户透视与账户列表；债务汇总卡片按方向进入 `DebtListScreen`。

记账弹窗根据 `semanticType` 动态渲染字段，避免一次性展示无关输入。信用卡还款与借入还款在类型选择器中分别显示为“信用卡还款”和“还款”；历史 `INVEST_TRANSFER` 不出现在类型选择器中，按“转账”展示和修改。

界面术语统一：固定 `Category` 显示为“收支类型”（支出/收入），`SubCategory` 显示为“分类”，
`Project` 显示为“细项”。分类管理页以“支出分类/收入分类”两个 Tab 切换；新增分类时可同时
添加多个细项，细项在记账表单中按所选分类联动加载且为选填。

## 9. 兼容与适配

- targetSdk/compileSdk 37，minSdk 34；确认 Room、Compose、KSP 依赖支持 16KB 页大小。
- 文件导出/导入使用 SAF，不申请 `MANAGE_EXTERNAL_STORAGE`。
- 小米 HyperOS 上测试 SAF 选择器、返回结果、后台进程被杀后的状态恢复。
- 时间选择器使用系统组件，处理时区与夏令时；存储 epoch + 展示文本双字段。
- 数据库 schema 导出，启用 Room Migration；v1 初始版本提供完整建表。

## 10. 测试计划

| 类型 | 用例 |
|---|---|
| 单元测试 | 金额格式化、语义类型校验、债务结清计算、v2 备份写入/解析往返、旧版与部分备份拒绝、投资买卖方向映射、退款弱关联与历史 `INVEST_TRANSFER` 归一化。 |
| DAO/事务测试 | 余额不足回滚、信用卡超额回滚、转账双分录原子性、修改回滚、信用卡还款与借入还款分离、退款入账信用卡与删除原支出、v2 导入替换主数据与后补记余额恢复、历史 `INVEST_TRANSFER` 导入。 |
| UI 测试 | 记账主路径、修改删除、透视筛选、导出流程、完整/部分备份导入提示。 |
| 兼容测试 | 小米17U、红米K80U，Android 17，深浅色，字体缩放。 |
| 性能测试 | 1 万交易组列表与导出。 |
| 数据一致性 | 随机生成 1000 笔操作后校验账户余额 = 初始 + 分录汇总。 |

## 11. 发布与后续扩展

- v1 发布前完成数据库一致性自检工具：扫描 `ledger_entries` 汇总与 `accounts.balance_cents` 是否一致。
- v2 备份格式已支持完整导出与恢复；旧版 v1 CSV 不再支持导入。历史 `INVEST_TRANSFER` 记录仍可读取与导入，编辑保存后自动迁移为 `TRANSFER`。
- 后续扩展：多币种（账户增加 currency）、预算、周期记账、应用锁、云备份。当前交易组+分录模型可直接支持多账户联动与报表扩展，无需推翻流水结构。

## 12. 已确认设计决策

- **退款关联**：退款的 `linkedGroupId` 指向原支出交易组，但为可选弱引用；不强制原支出存在，删除原支出不级联、不阻断退款。退款按自身发生时间冲减区间支出，不进入类别占比；退款可入账借记卡/现金/信用卡（信用卡退款不超过当前欠款）。
- **CSV v2 导入**：仅接受完整备份；要求当前无交易组、分录或债务，随后在单事务内替换账户/分类/项目/往来对象并写入快照；余额与债务按快照恢复，不重放。历史 `INVEST_TRANSFER`、悬空的退款关联、早期备份中超额度欠款均按快照接受。
- **投资划转**：`INVEST_TRANSFER` 仅为历史值，新转账统一使用 `TRANSFER`，两端不能是信用卡、可含投资账户；旧记录展示为“转账”，编辑保存后迁移为 `TRANSFER`；投资透视按涉及投资账户的转账分录统计（兼容旧类型）。
- **投资透视区间**：投资透视使用独立于收支的统计区间（默认本月，可切换本年/至今/自定义），仅作用于期间转入/转出与买入/卖出；收支区间仅作用于收支与类别。两个区间互不影响，总投资资产仍为当前快照。

