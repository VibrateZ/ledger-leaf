package com.ledgerleaf.app.model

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
                "喜茶", "奈雪", "蜜雪", "美团", "饿了么", "食堂", "火锅", "烧烤", "烘焙", "面包", "便利蜂",
                "罗森", "全家", "7-11", "711", "餐饮服务", "早餐", "午餐", "晚餐", "小吃",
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
}
