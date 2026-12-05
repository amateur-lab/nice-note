# NiceNote 品牌与图标规范

> 预览：用浏览器打开 `docs/branding/brand-sheet.svg`，可查看遮罩效果、应用内组合与导航图标。

## 1. 设计概念

**折角账页 + 对勾。**

| 元素 | 含义 |
|---|---|
| 账页 | 记账本，呼应产品名中的 Note |
| 折角 | 翻页与日常记录，是整套图形中唯一的彩色细节 |
| 对勾 | 记好了、账目对得上、债务已结清 |

图形不含文字、渐变和阴影，靠轮廓与负空间表达含义，缩小到 24dp 仍能辨认。圆角与圆头端点统一使用“纸感”曲线，避免尖锐的金融符号。

## 2. 色彩

| Token | 色值 | 用途 |
|---|---|---|
| `brand_pine` 松墨绿 | `#175544` | 图标底色、对勾、应用内徽标底 |
| `brand_cream` 米纸白 | `#F6F0E1` | 账页纸面 |
| `brand_mint` 薄荷绿 | `#A8D5BE` | 折角，唯一的强调色 |

启动图标背景层固定使用松墨绿。深色模式下徽标底色不变，米纸白保证对比度。

## 3. 几何规格

- 画布：108 × 108dp，内容位于中心 72dp 可视区，关键轮廓收在 66dp 安全圆内，圆形/方形/圆角遮罩均不裁切。
- 启动图标账页：46 × 54，圆角 11，折角 14，对勾线宽 7。
- 应用内徽标账页：56 × 64，圆角 12，折角 16，对勾线宽 8。
- 对勾端点与拐角全部为圆头；折角为单一直角三角形，与账页缺口共边。
- 对勾与账页同色（松墨绿），视觉上形成镂空而不是描边。

## 4. 资产清单

| 文件 | 用途 |
|---|---|
| `app/src/main/res/values/colors.xml` | 品牌色与启动图标背景色 |
| `app/src/main/res/drawable/ic_brand_logo.xml` | 应用内徽标（顶栏，30dp） |
| `app/src/main/res/drawable/ic_launcher_foreground.xml` | 自适应启动图标前景 |
| `app/src/main/res/drawable/ic_launcher_monochrome.xml` | Android 13+ 主题图标单色层（仅对勾） |
| `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml` | 自适应启动图标 |
| `app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml` | 圆形启动图标 |
| `app/src/main/res/mipmap-anydpi-v33/ic_launcher.xml` | 含 monochrome 层的自适应图标 |
| `app/src/main/res/mipmap-anydpi-v33/ic_launcher_round.xml` | 含 monochrome 层的圆形图标 |
| `app/src/main/res/drawable/ic_nav_records.xml` | 底部导航：记账 |
| `app/src/main/res/drawable/ic_nav_overview.xml` | 底部导航：账户透视 |
| `app/src/main/res/drawable/ic_nav_export.xml` | 底部导航：导出备份 |
| `docs/branding/brand-sheet.svg` | 品牌预览图（非构建资源） |

## 5. 使用规范

- 应用内徽标固定 30dp，与 “NiceNote” 文字间距 10dp；保持正方形比例，不拉伸、不旋转。
- 不改变品牌色，不添加描边、投影、渐变或文字。
- 徽标最小使用尺寸 24dp；低于该尺寸时只使用对勾符号。
- 单色主题图标只保留对勾，由系统着色，不手动指定主题色。
- 启动图标不额外铺设圆角或圆形底板，遮罩交由启动器处理。

## 6. 导航图标

三枚图标统一 24dp 画布、2dp 圆头线宽（柱状图为 2.5dp），与品牌图形共用松墨绿作为预览色；实际渲染由 Compose `Icon` 按当前主题着色。

| 图标 | 语义 |
|---|---|
| 账页 + 三条记录 | 记账列表，与品牌账页呼应 |
| 递增柱状图 | 账户透视、统计 |
| 托盘 + 向外箭头 | 导出备份 |
