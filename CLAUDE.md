# NiceNote — 项目指令

## 必读文档（每次开始任务前按顺序阅读）
1. `docs/requirements.md` — 功能范围、业务规则、验收标准
2. `docs/technical-design.md` — 架构、数据模型、事务设计
3. `docs/version-matrix.md` — 锁定版本链，不得擅自更改

## 硬性约束
- 架构：Compose → ViewModel(StateFlow<UiState>) → UseCase → Repository → Room
- 所有写操作必须包裹在 Room 的 `withTransaction` 中，余额扣减使用原子 SQL
- 金额使用 Long 存“分”，不得使用 Float/Double 计算余额
- 类别固定枚举；类型与项目可自定义
- 信用卡剩余额度只读，由“额度 − 欠款”计算
- 版本链严格按 `docs/version-matrix.md` 执行，不追新、不擅自升级

## 工作方式
- 每次只推进一个垂直切片（从 UI 到 DAO 打通一条完整链路）
- 每个切片完成后必须通过编译和已有测试，再进入下一片
- 遇到文档未覆盖的模糊点，先问我，不要自行发挥 
- 不要运行 ./gradlew 或任何 Android 构建命令。构建在 Windows 端由用户手动完成。切片完成后只需报告改了哪些文件、是否可能影响编译，由用户拉取后在 Windows 上验证

