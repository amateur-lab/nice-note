package lab.amateur.note.data.local

import lab.amateur.note.domain.model.SubCategoryType

/**
 * 首次安装的默认分类与细项（最终定稿版）。
 *
 * 仅由首次补种流程使用；历史 MIGRATION_3_4 仍使用 [defaultSubCategories] /
 * [defaultProjects]，保证已发布迁移的行为不变。补种时分类与细项 id 均生成 UUID，
 * 避免与用户已存在（甚至已改名）的旧默认 id 冲突。
 */
data class DefaultCategorySeed(
    val name: String,
    val type: SubCategoryType,
    val projectNames: List<String>,
)

val defaultCategorySeeds: List<DefaultCategorySeed> = listOf(
    // ===== 收入分类 =====
    DefaultCategorySeed(
        name = "工资薪金",
        type = SubCategoryType.INCOME,
        projectNames = listOf(
            "基础工资",
            "绩效",
            "季度奖",
            "年终奖",
            "餐饮补贴",
            "交通补贴",
            "住房补贴",
        ),
    ),
    DefaultCategorySeed(
        name = "副业劳务",
        type = SubCategoryType.INCOME,
        projectNames = listOf(
            "兼职",
            "接单",
            "自由职业",
        ),
    ),
    DefaultCategorySeed(
        name = "资产收益",
        type = SubCategoryType.INCOME,
        projectNames = listOf(
            "存款利息",
            "理财/基金收益",
        ),
    ),
    DefaultCategorySeed(
        name = "偶然收入",
        type = SubCategoryType.INCOME,
        projectNames = listOf(
            "红包",
            "中奖",
        ),
    ),
    DefaultCategorySeed(
        name = "其他收入",
        type = SubCategoryType.INCOME,
        projectNames = listOf("其他"),
    ),

    // ===== 支出分类 =====
    DefaultCategorySeed(
        name = "饮食",
        type = SubCategoryType.EXPENSE,
        projectNames = listOf(
            "早餐",
            "午餐",
            "晚餐",
            "食材",
            "水果",
            "饮用水",
            "饮料",
            "零食",
            "糕点",
            "牛奶",
        ),
    ),
    DefaultCategorySeed(
        name = "居住",
        type = SubCategoryType.EXPENSE,
        projectNames = listOf(
            "房租",
            "房贷",
            "水电燃气",
            "物业费",
            "家用耗材",
            "家居维修",
            "居家杂费",
        ),
    ),
    DefaultCategorySeed(
        name = "交通",
        type = SubCategoryType.EXPENSE,
        projectNames = listOf(
            "地铁",
            "公交",
            "打车",
            "充能",
            "燃油",
            "停车费",
            "车辆保养",
            "违章费用",
        ),
    ),
    DefaultCategorySeed(
        name = "通讯数码",
        type = SubCategoryType.EXPENSE,
        projectNames = listOf(
            "话费",
            "宽带",
            "手机",
            "电脑",
            "耳机",
            "充电器",
            "数码配件",
        ),
    ),
    DefaultCategorySeed(
        name = "穿戴护肤",
        type = SubCategoryType.EXPENSE,
        projectNames = listOf(
            "衣服",
            "鞋子",
            "包包",
            "护肤品",
            "化妆品",
            "理发",
            "个人护理",
        ),
    ),
    DefaultCategorySeed(
        name = "医疗健康",
        type = SubCategoryType.EXPENSE,
        projectNames = listOf(
            "挂号费",
            "门诊",
            "药品",
            "体检",
            "保健品",
            "健身",
            "运动",
        ),
    ),
    DefaultCategorySeed(
        name = "学习成长",
        type = SubCategoryType.EXPENSE,
        projectNames = listOf(
            "书籍",
            "课程",
            "教材",
            "文具",
            "考试",
        ),
    ),
    DefaultCategorySeed(
        name = "娱乐休闲",
        type = SubCategoryType.EXPENSE,
        projectNames = listOf(
            "电影",
            "演出",
            "展览",
            "游戏",
            "游乐项目",
            "聚会",
        ),
    ),
    DefaultCategorySeed(
        name = "旅游户外",
        type = SubCategoryType.EXPENSE,
        projectNames = listOf(
            "报团/活动费",
            "住宿",
            "门票观光",
            "装备租赁",
            "纪念品",
        ),
    ),
    DefaultCategorySeed(
        name = "人情往来",
        type = SubCategoryType.EXPENSE,
        projectNames = listOf(
            "红包礼金",
            "礼品",
        ),
    ),
    DefaultCategorySeed(
        name = "保险",
        type = SubCategoryType.EXPENSE,
        projectNames = listOf(
            "车险",
            "重疾险",
            "意外险",
        ),
    ),
    DefaultCategorySeed(
        name = "其他支出",
        type = SubCategoryType.EXPENSE,
        projectNames = listOf("其他"),
    ),
)
