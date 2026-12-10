package com.ledgerleaf.app.model

import java.time.LocalDateTime
import java.util.Locale

internal object CategoryInference {
    fun infer(
        kind: EntryKind,
        categoryText: String = "",
        merchant: String = "",
        item: String = "",
        tradeType: String = "",
    ): Category {
        val text = "$categoryText $merchant $item $tradeType".lowercase(Locale.ROOT)
        if (text.isBlank()) return Category.Other

        if (kind == EntryKind.Income && listOf("工资", "薪资", "薪酬", "奖金", "发薪", "报销").any { it in text }) {
            return Category.Salary
        }
        if (listOf(
                "餐饮", "美食", "外卖", "咖啡", "奶茶", "肯德基", "麦当劳", "星巴克", "瑞幸", "库迪", "霸王茶姬",
                "喜茶", "奈雪", "蜜雪", "古茗", "茶百道", "沪上阿姨", "一点点", "美团", "饿了么", "食堂", "火锅",
                "烧烤", "烘焙", "面包", "蛋糕", "甜品", "甜点", "零食", "便利蜂", "罗森", "全家", "7-11", "711",
                "餐饮服务", "早餐", "午餐", "晚餐", "宵夜", "夜宵", "小吃", "沙县", "面馆", "粉面", "麻辣烫",
            ).any { it in text }
        ) {
            return Category.Food
        }
        if (listOf(
                "交通", "出行", "地铁", "公交", "滴滴", "打车", "高德", "曹操", "t3", "12306", "铁路",
                "火车", "高铁", "机票", "航空", "加油", "石化", "石油", "停车", "高速", "etc", "单车",
                "哈啰", "青桔", "车票", "充电桩",
            ).any { it in text }
        ) {
            return Category.Transport
        }
        if (listOf("医疗", "健康", "医院", "药房", "药店", "诊所", "体检", "挂号", "牙科", "医保").any { it in text }) {
            return Category.Health
        }
        if (listOf("缴费", "充值", "水费", "电费", "燃气", "话费", "流量", "移动", "联通", "电信", "通讯", "暖气", "物业费", "宽带", "保险").any { it in text }) {
            return Category.Bills
        }
        if (listOf("学习", "教育", "培训", "图书", "书店", "书房", "课程", "考试", "文具", "知乎", "得到", "学费").any { it in text }) {
            return Category.Study
        }
        if (listOf("居家", "家居", "家装", "房租", "物业", "快递", "菜鸟", "顺丰", "丰巢", "维修", "保洁", "家具", "住房").any { it in text }) {
            return Category.Home
        }
        if (listOf(
                "休闲", "娱乐", "运动", "电影", "影院", "猫眼", "淘票票", "游戏", "steam", "腾讯视频",
                "爱奇艺", "哔哩哔哩", "bilibili", "网易云", "qq音乐", "ktv", "旅游", "酒店", "民宿", "景区", "健身",
            ).any { it in text }
        ) {
            return Category.Leisure
        }
        if (listOf(
                "购物", "日用", "百货", "服饰", "数码", "淘宝", "天猫", "京东", "拼多多", "唯品会",
                "得物", "小红书", "抖音", "超市", "盒马", "山姆", "沃尔玛", "屈臣氏", "名创", "宜家", "商城", "水果", "生鲜",
            ).any { it in text }
        ) {
            return Category.Shopping
        }
        if (kind == EntryKind.Income && categoryText.contains("收入")) {
            return Category.Salary
        }
        return Category.Other
    }

    /**
     * Infers a lightweight optional subcategory from merchant/item keywords and (for Food) time of day.
     * Returns "" when no high-confidence subcategory matches.
     */
    fun inferSubCategory(
        category: Category,
        occurredAt: LocalDateTime? = null,
        categoryText: String = "",
        merchant: String = "",
        item: String = "",
        tradeType: String = "",
    ): String {
        val text = "$categoryText $merchant $item $tradeType".lowercase(Locale.ROOT)
        return when (category) {
            Category.Food -> when {
                listOf(
                    "咖啡", "奶茶", "茶饮", "星巴克", "瑞幸", "库迪", "霸王茶姬", "喜茶", "奈雪", "蜜雪",
                    "古茗", "茶百道", "沪上阿姨", "一点点", "coco", "柠檬茶", "果茶", "饮料", "拿铁", "美式",
                ).any { it in text } -> "饮品咖啡"
                listOf(
                    "甜点", "甜品", "蛋糕", "烘焙", "面包", "冰淇淋", "雪糕", "零食", "糖果", "糕点",
                    "良品铺子", "三只松鼠", "来伊份", "好利来", "鲍师傅", "桃李", "饼干", "泡芙", "慕斯",
                ).any { it in text } -> "甜点零食"
                listOf("早餐", "早点", "豆浆", "油条", "包子", "煎饼", "粥铺", "早餐店").any { it in text } -> "早餐"
                listOf("午餐", "午饭", "工作餐", "便当", "盖浇饭").any { it in text } -> "午餐"
                listOf("晚餐", "晚饭").any { it in text } -> "晚餐"
                listOf("宵夜", "夜宵", "烧烤", "串串", "酒吧", "聚餐", "火锅", "烤肉", "大排档", "小龙虾").any { it in text } -> "宵夜聚餐"
                occurredAt != null -> {
                    val minutes = occurredAt.hour * 60 + occurredAt.minute
                    when {
                        minutes in (5 * 60) until (10 * 60 + 30) -> "早餐"
                        minutes in (10 * 60 + 30) until (14 * 60 + 30) -> "午餐"
                        minutes in (16 * 60 + 30) until (21 * 60) -> "晚餐"
                        minutes >= (21 * 60) || minutes < (4 * 60) -> "宵夜聚餐"
                        else -> ""
                    }
                }
                else -> ""
            }
            Category.Transport -> when {
                listOf("12306", "铁路", "火车", "高铁", "机票", "航空", "车票", "客运", "船票").any { it in text } -> "长途出行"
                listOf("滴滴", "打车", "高德打车", "曹操", "t3", "享道", "首汽", "网约车", "出租车").any { it in text } -> "打车"
                listOf("加油", "石化", "石油", "停车", "高速", "etc", "充电桩", "洗车").any { it in text } -> "油费停车"
                listOf("地铁", "公交", "单车", "哈啰", "青桔", "交通卡", "乘车码", "公共交通").any { it in text } -> "公共交通"
                else -> ""
            }
            Category.Shopping -> when {
                listOf("水果", "生鲜", "盒马", "买菜", "百果", "菜市场", "蔬菜").any { it in text } -> "生鲜水果"
                listOf("数码", "apple", "苹果", "华为", "小米", "电器", "电脑", "手机", "耳机", "键盘", "充电器").any { it in text } -> "数码电器"
                listOf("服饰", "服装", "优衣库", "衣服", "鞋", "包", "耐克", "阿迪").any { it in text } -> "服饰鞋包"
                listOf("日用", "百货", "超市", "山姆", "沃尔玛", "屈臣氏", "名创", "宜家", "商城", "淘宝", "天猫", "京东", "拼多多").any { it in text } -> "日用百货"
                else -> ""
            }
            Category.Home -> when {
                listOf("房租", "物业", "住房").any { it in text } -> "房租物业"
                listOf("快递", "菜鸟", "顺丰", "丰巢", "中通", "圆通", "申通", "韵达").any { it in text } -> "快递寄件"
                listOf("维修", "保洁", "家政").any { it in text } -> "维修保洁"
                listOf("家居", "家装", "家具", "居家").any { it in text } -> "家居日用"
                else -> ""
            }
            Category.Leisure -> when {
                listOf("电影", "影院", "猫眼", "淘票票", "腾讯视频", "爱奇艺", "哔哩哔哩", "bilibili", "网易云", "qq音乐", "会员").any { it in text } -> "影音会员"
                listOf("游戏", "steam", "switch", "psn", "任天堂", "ktv", "桌游").any { it in text } -> "游戏娱乐"
                listOf("健身", "运动", "羽毛球", "游泳", "球馆").any { it in text } -> "运动健身"
                listOf("旅游", "酒店", "民宿", "景区", "门票").any { it in text } -> "旅行住宿"
                else -> ""
            }
            Category.Health -> when {
                listOf("药房", "药店", "买药", "医药").any { it in text } -> "买药"
                listOf("体检", "保健", "牙科", "口腔").any { it in text } -> "体检保健"
                listOf("医院", "诊所", "挂号", "医保", "医疗").any { it in text } -> "门诊就医"
                else -> ""
            }
            Category.Study -> when {
                listOf("图书", "书店", "书房", "书籍").any { it in text } -> "图书资料"
                listOf("课程", "培训", "教育", "知乎", "得到", "学费", "考试").any { it in text } -> "课程培训"
                listOf("文具", "办公", "笔记").any { it in text } -> "文具工具"
                else -> ""
            }
            Category.Bills -> when {
                listOf("话费", "流量", "移动", "联通", "电信", "通讯").any { it in text } -> "话费流量"
                listOf("水费", "电费", "燃气", "暖气").any { it in text } -> "水电燃气"
                listOf("宽带", "保险", "物业费").any { it in text } -> "宽带保险"
                else -> ""
            }
            Category.Salary -> when {
                listOf("报销").any { it in text } -> "报销"
                listOf("奖金", "补贴", "分红", "绩效").any { it in text } -> "奖金补贴"
                listOf("工资", "薪资", "薪酬", "发薪").any { it in text } -> "月薪"
                listOf("兼职", "副业", "稿费", "闲鱼").any { it in text } -> "副业收入"
                else -> ""
            }
            Category.Other -> ""
        }
    }
}
