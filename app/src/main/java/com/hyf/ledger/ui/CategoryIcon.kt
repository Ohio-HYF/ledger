package com.hyf.ledger.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.min

/**
 * A small, local line icon set for category leaves.  The artwork follows the
 * same 1.8dp stroke and rounded caps throughout, so it stays crisp at the
 * small sizes used by the iCost-style picker.  Keeping the paths local avoids
 * a runtime network dependency on iconfont.cn while retaining an iconfont-like
 * monochrome appearance.
 */
@Composable
fun CategoryGlyph(
    categoryId: String? = null,
    categoryName: String? = null,
    tint: Color,
    size: Dp = 22.dp,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.then(Modifier)) {
        drawCategoryGlyph(categoryId ?: categoryName.orEmpty(), tint)
    }
}

/** Stable token mapping: every built-in leaf gets a semantic icon token. */
fun categoryIconToken(categoryId: String?, categoryName: String?): String {
    val id = categoryId.orEmpty()
    when (id) {
        "food" -> return "food.meal"
        "transport" -> return "transport.public"
        "shopping" -> return "shopping.misc"
        "daily" -> return "daily.supermarket"
        "housing" -> return "housing.rent"
        "telecom" -> return "telecom.phone"
        "medical" -> return "medical.clinic"
        "entertainment" -> return "entertainment.movie"
        "education" -> return "education.tuition"
        "social" -> return "social.gift"
        "repayment" -> return "repayment.mortgage"
        "transfer" -> return "transfer.out"
        "other" -> return "other.fee"
        "income" -> return "income.salary"
    }
    if (id.isNotBlank()) return id
    return when (categoryName) {
        "正餐" -> "food.meal"
        "快餐" -> "food.fastfood"
        "咖啡奶茶" -> "food.cafe"
        "外卖" -> "food.takeout"
        "零食酒水" -> "food.snack"
        "聚餐" -> "food.gathering"
        "打车" -> "transport.taxi"
        "公共交通" -> "transport.public"
        "加油" -> "transport.fuel"
        "停车" -> "transport.parking"
        "火车飞机" -> "transport.travel"
        "共享单车" -> "transport.bike"
        "服饰鞋包" -> "shopping.clothes"
        "数码电器" -> "shopping.digital"
        "美妆个护" -> "shopping.beauty"
        "家居" -> "shopping.home"
        "母婴" -> "shopping.baby"
        "图书文具" -> "shopping.books"
        "其他购物" -> "shopping.misc"
        "超市便利店" -> "daily.supermarket"
        "日用百货" -> "daily.goods"
        "清洁用品" -> "daily.cleaning"
        "房租" -> "housing.rent"
        "物业" -> "housing.property"
        "水电燃气" -> "housing.utility"
        "维修" -> "housing.repair"
        "话费" -> "telecom.phone"
        "宽带" -> "telecom.broadband"
        "会员订阅" -> "telecom.subscription"
        "门诊购药" -> "medical.clinic"
        "体检" -> "medical.checkup"
        "保险" -> "medical.insurance"
        "电影演出" -> "entertainment.movie"
        "游戏" -> "entertainment.game"
        "旅游" -> "entertainment.trip"
        "运动健身" -> "entertainment.sport"
        "KTV酒吧" -> "entertainment.bar"
        "学费培训" -> "education.tuition"
        "书籍课程" -> "education.course"
        "考试" -> "education.exam"
        "红包" -> "social.redpacket"
        "礼金" -> "social.gift"
        "请客" -> "social.treat"
        "捐赠" -> "social.donate"
        "房贷" -> "repayment.mortgage"
        "车贷" -> "repayment.carloan"
        "其他还款" -> "repayment.other"
        "转出" -> "transfer.out"
        "转入" -> "transfer.in"
        "未分类" -> "other.uncategorized"
        "手续费" -> "other.fee"
        "工资" -> "income.salary"
        "奖金" -> "income.bonus"
        "报销" -> "income.reimbursement"
        "投资理财" -> "income.investment"
        "其他收入" -> "income.other"
        "收入" -> "income.salary"
        "餐饮" -> "food"
        "交通" -> "transport"
        "购物" -> "shopping"
        "日用" -> "daily"
        "居住" -> "housing"
        "通讯" -> "telecom"
        "医疗" -> "medical"
        "娱乐" -> "entertainment"
        "教育" -> "education"
        "人情" -> "social"
        "还款" -> "repayment"
        "转账" -> "transfer"
        else -> "other"
    }
}

private fun DrawScope.drawCategoryGlyph(raw: String, tint: Color) {
    val token = raw.lowercase()
    val s = min(size.width, size.height)
    val w = s * .075f
    val stroke = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val c = tint
    fun line(a: Offset, b: Offset) = drawLine(c, a, b, w, StrokeCap.Round)
    fun rect(l: Float, t: Float, r: Float, b: Float) = drawRect(c, Offset(l, t), Size(r - l, b - t), style = stroke)
    fun circle(x: Float, y: Float, r: Float) = drawCircle(c, r, Offset(x, y), style = stroke)
    fun path(block: Path.() -> Unit) = Path().also(block).let { drawPath(it, c, style = stroke) }
    val x = { v: Float -> v * s }
    val y = { v: Float -> v * s }

    when {
        token.endsWith("meal") -> { path { moveTo(x(.18f), y(.58f)); quadraticTo(x(.5f), y(.78f), x(.82f), y(.58f)); moveTo(x(.22f), y(.58f)); lineTo(x(.78f), y(.58f)) }; drawArc(c, 45f, 90f, false, Offset(x(.28f), y(.3f)), Size(x(.44f), y(.44f)), style = stroke) }
        token.endsWith("fastfood") -> { rect(x(.2f), y(.46f), x(.8f), y(.72f)); line(Offset(x(.26f), y(.4f)), Offset(x(.74f), y(.4f))); line(Offset(x(.3f), y(.55f)), Offset(x(.7f), y(.55f))) }
        token.endsWith("cafe") -> { path { moveTo(x(.25f), y(.34f)); lineTo(x(.7f), y(.34f)); lineTo(x(.65f), y(.7f)); lineTo(x(.3f), y(.7f)); close() }; drawArc(c, -90f, 180f, false, Offset(x(.58f), y(.42f)), Size(x(.25f), y(.2f)), style = stroke); line(Offset(x(.3f), y(.8f)), Offset(x(.7f), y(.8f))) }
        token.endsWith("takeout") -> { path { moveTo(x(.25f), y(.35f)); lineTo(x(.75f), y(.35f)); lineTo(x(.68f), y(.8f)); lineTo(x(.32f), y(.8f)); close(); moveTo(x(.4f), y(.35f)); quadraticTo(x(.5f), y(.12f), x(.6f), y(.35f)) } }
        token.endsWith("snack") -> { rect(x(.34f), y(.22f), x(.66f), y(.8f)); line(Offset(x(.34f), y(.32f)), Offset(x(.66f), y(.32f))); line(Offset(x(.4f), y(.55f)), Offset(x(.6f), y(.55f))) }
        token.endsWith("gathering") -> { circle(x(.5f), y(.28f), x(.11f)); circle(x(.25f), y(.43f), x(.1f)); circle(x(.75f), y(.43f), x(.1f)); path { moveTo(x(.28f), y(.78f)); quadraticTo(x(.5f), y(.55f), x(.72f), y(.78f)); moveTo(x(.1f), y(.78f)); quadraticTo(x(.25f), y(.6f), x(.38f), y(.78f)); moveTo(x(.62f), y(.78f)); quadraticTo(x(.75f), y(.6f), x(.9f), y(.78f)) } }
        token.endsWith("taxi") -> { path { moveTo(x(.16f), y(.62f)); lineTo(x(.23f), y(.42f)); lineTo(x(.7f), y(.42f)); lineTo(x(.84f), y(.62f)); lineTo(x(.84f), y(.76f)); lineTo(x(.16f), y(.76f)); close() }; circle(x(.28f), y(.76f), x(.06f)); circle(x(.72f), y(.76f), x(.06f)); line(Offset(x(.32f), y(.42f)), Offset(x(.4f), y(.27f))); line(Offset(x(.4f), y(.27f)), Offset(x(.6f), y(.27f))) }
        token.endsWith("public") -> { rect(x(.2f), y(.28f), x(.8f), y(.73f)); line(Offset(x(.2f), y(.42f)), Offset(x(.8f), y(.42f))); circle(x(.34f), y(.75f), x(.05f)); circle(x(.66f), y(.75f), x(.05f)); line(Offset(x(.34f), y(.28f)), Offset(x(.34f), y(.18f))); line(Offset(x(.66f), y(.28f)), Offset(x(.66f), y(.18f))) }
        token.endsWith("fuel") -> { rect(x(.33f), y(.25f), x(.66f), y(.8f)); path { moveTo(x(.66f), y(.35f)); lineTo(x(.82f), y(.35f)); lineTo(x(.82f), y(.58f)) }; line(Offset(x(.4f), y(.4f)), Offset(x(.59f), y(.4f))) }
        token.endsWith("parking") -> { rect(x(.22f), y(.2f), x(.78f), y(.8f)); path { moveTo(x(.4f), y(.7f)); lineTo(x(.4f), y(.3f)); lineTo(x(.58f), y(.3f)); quadraticTo(x(.72f), y(.3f), x(.58f), y(.5f)); lineTo(x(.4f), y(.5f)) } }
        token.endsWith("travel") -> { path { moveTo(x(.12f), y(.55f)); lineTo(x(.88f), y(.55f)); moveTo(x(.5f), y(.18f)); lineTo(x(.5f), y(.82f)); moveTo(x(.28f), y(.35f)); lineTo(x(.72f), y(.75f)); moveTo(x(.72f), y(.35f)); lineTo(x(.28f), y(.75f)) } }
        token.endsWith("bike") -> { circle(x(.28f), y(.68f), x(.15f)); circle(x(.74f), y(.68f), x(.15f)); path { moveTo(x(.28f), y(.68f)); lineTo(x(.45f), y(.4f)); lineTo(x(.62f), y(.68f)); lineTo(x(.28f), y(.68f)); moveTo(x(.45f), y(.4f)); lineTo(x(.7f), y(.4f)); lineTo(x(.74f), y(.68f)) } }
        token.endsWith("clothes") -> { path { moveTo(x(.36f), y(.25f)); lineTo(x(.5f), y(.38f)); lineTo(x(.64f), y(.25f)); lineTo(x(.8f), y(.38f)); lineTo(x(.67f), y(.48f)); lineTo(x(.64f), y(.8f)); lineTo(x(.36f), y(.8f)); lineTo(x(.33f), y(.48f)); lineTo(x(.2f), y(.38f)); close() } }
        token.endsWith("digital") -> { rect(x(.25f), y(.18f), x(.75f), y(.82f)); circle(x(.5f), y(.7f), x(.03f)) }
        token.endsWith("beauty") -> { circle(x(.5f), y(.5f), x(.3f)); circle(x(.4f), y(.46f), x(.025f)); circle(x(.6f), y(.46f), x(.025f)); path { moveTo(x(.38f), y(.6f)); quadraticTo(x(.5f), y(.68f), x(.62f), y(.6f)) } }
        token.endsWith("home") || token == "housing" -> { path { moveTo(x(.18f), y(.5f)); lineTo(x(.5f), y(.2f)); lineTo(x(.82f), y(.5f)); lineTo(x(.76f), y(.5f)); lineTo(x(.76f), y(.8f)); lineTo(x(.24f), y(.8f)); lineTo(x(.24f), y(.5f)); close() }; rect(x(.44f), y(.6f), x(.56f), y(.8f)) }
        token.endsWith("baby") -> { circle(x(.5f), y(.42f), x(.22f)); path { moveTo(x(.28f), y(.78f)); quadraticTo(x(.5f), y(.58f), x(.72f), y(.78f)) }; circle(x(.42f), y(.4f), x(.02f)); circle(x(.58f), y(.4f), x(.02f)) }
        token.endsWith("books") || token.endsWith("course") -> { rect(x(.22f), y(.2f), x(.78f), y(.8f)); line(Offset(x(.5f), y(.2f)), Offset(x(.5f), y(.8f))); line(Offset(x(.3f), y(.36f)), Offset(x(.43f), y(.36f))); line(Offset(x(.57f), y(.36f)), Offset(x(.7f), y(.36f))) }
        token.endsWith("misc") -> { path { moveTo(x(.2f), y(.38f)); lineTo(x(.8f), y(.38f)); lineTo(x(.7f), y(.8f)); lineTo(x(.3f), y(.8f)); close(); moveTo(x(.35f), y(.38f)); quadraticTo(x(.5f), y(.18f), x(.65f), y(.38f)) } }
        token.endsWith("supermarket") -> { path { moveTo(x(.2f), y(.24f)); lineTo(x(.3f), y(.24f)); lineTo(x(.4f), y(.7f)); lineTo(x(.74f), y(.7f)); lineTo(x(.8f), y(.4f)); lineTo(x(.34f), y(.4f)) }; circle(x(.43f), y(.8f), x(.05f)); circle(x(.72f), y(.8f), x(.05f)) }
        token.endsWith("goods") -> { rect(x(.2f), y(.3f), x(.8f), y(.76f)); line(Offset(x(.35f), y(.3f)), Offset(x(.4f), y(.18f))); line(Offset(x(.4f), y(.18f)), Offset(x(.6f), y(.18f))); line(Offset(x(.6f), y(.18f)), Offset(x(.65f), y(.3f))) }
        token.endsWith("cleaning") -> { path { moveTo(x(.38f), y(.22f)); lineTo(x(.62f), y(.22f)); lineTo(x(.57f), y(.8f)); lineTo(x(.43f), y(.8f)); close(); moveTo(x(.3f), y(.8f)); lineTo(x(.7f), y(.8f)); moveTo(x(.3f), y(.7f)); lineTo(x(.18f), y(.85f)); moveTo(x(.7f), y(.7f)); lineTo(x(.82f), y(.85f)) } }
        token.endsWith("rent") || token.endsWith("property") -> { path { moveTo(x(.18f), y(.48f)); lineTo(x(.5f), y(.2f)); lineTo(x(.82f), y(.48f)); lineTo(x(.76f), y(.48f)); lineTo(x(.76f), y(.8f)); lineTo(x(.24f), y(.8f)); lineTo(x(.24f), y(.48f)); close() }; line(Offset(x(.4f), y(.8f)), Offset(x(.4f), y(.58f))); line(Offset(x(.4f), y(.58f)), Offset(x(.6f), y(.58f))); line(Offset(x(.6f), y(.58f)), Offset(x(.6f), y(.8f))) }
        token.endsWith("utility") -> { path { moveTo(x(.5f), y(.18f)); quadraticTo(x(.2f), y(.5f), x(.5f), y(.82f)); quadraticTo(x(.8f), y(.5f), x(.5f), y(.18f)); close() }; line(Offset(x(.5f), y(.36f)), Offset(x(.5f), y(.68f))) }
        token.endsWith("repair") -> { path { moveTo(x(.7f), y(.22f)); lineTo(x(.8f), y(.32f)); lineTo(x(.48f), y(.64f)); lineTo(x(.38f), y(.54f)); close(); line(Offset(x(.34f), y(.64f)), Offset(x(.2f), y(.8f))); line(Offset(x(.2f), y(.8f)), Offset(x(.34f), y(.66f))) } }
        token.endsWith("phone") -> { rect(x(.28f), y(.18f), x(.72f), y(.82f)); circle(x(.5f), y(.72f), x(.03f)) }
        token.endsWith("broadband") -> { path { moveTo(x(.2f), y(.55f)); quadraticTo(x(.5f), y(.25f), x(.8f), y(.55f)); moveTo(x(.3f), y(.67f)); quadraticTo(x(.5f), y(.47f), x(.7f), y(.67f)) }; circle(x(.5f), y(.78f), x(.03f)) }
        token.endsWith("subscription") -> { rect(x(.2f), y(.2f), x(.8f), y(.8f)); path { moveTo(x(.35f), y(.5f)); lineTo(x(.65f), y(.5f)); moveTo(x(.5f), y(.35f)); lineTo(x(.5f), y(.65f)) } }
        token.endsWith("clinic") || token.endsWith("checkup") || token.endsWith("insurance") -> { rect(x(.22f), y(.22f), x(.78f), y(.78f)); line(Offset(x(.5f), y(.34f)), Offset(x(.5f), y(.66f))); line(Offset(x(.34f), y(.5f)), Offset(x(.66f), y(.5f))) }
        token.endsWith("movie") -> { rect(x(.2f), y(.28f), x(.8f), y(.72f)); line(Offset(x(.25f), y(.2f)), Offset(x(.35f), y(.3f))); line(Offset(x(.45f), y(.2f)), Offset(x(.55f), y(.3f))); line(Offset(x(.65f), y(.2f)), Offset(x(.75f), y(.3f))) }
        token.endsWith("game") -> { path { moveTo(x(.2f), y(.62f)); quadraticTo(x(.25f), y(.35f), x(.42f), y(.48f)); lineTo(x(.58f), y(.48f)); quadraticTo(x(.75f), y(.35f), x(.8f), y(.62f)); quadraticTo(x(.75f), y(.82f), x(.6f), y(.68f)); lineTo(x(.4f), y(.68f)); quadraticTo(x(.25f), y(.82f), x(.2f), y(.62f)); close() }; line(Offset(x(.31f), y(.56f)), Offset(x(.31f), y(.66f))); line(Offset(x(.26f), y(.61f)), Offset(x(.36f), y(.61f))); circle(x(.65f), y(.57f), x(.025f)); circle(x(.71f), y(.63f), x(.025f)) }
        token.endsWith("trip") -> { path { moveTo(x(.14f), y(.58f)); lineTo(x(.86f), y(.58f)); moveTo(x(.5f), y(.18f)); lineTo(x(.5f), y(.82f)); moveTo(x(.28f), y(.36f)); lineTo(x(.72f), y(.76f)); moveTo(x(.72f), y(.36f)); lineTo(x(.28f), y(.76f)) } }
        token.endsWith("sport") -> { circle(x(.5f), y(.5f), x(.3f)); path { moveTo(x(.35f), y(.65f)); lineTo(x(.65f), y(.35f)); moveTo(x(.28f), y(.5f)); lineTo(x(.72f), y(.5f)) } }
        token.endsWith("bar") -> { path { moveTo(x(.3f), y(.3f)); lineTo(x(.7f), y(.3f)); lineTo(x(.55f), y(.55f)); lineTo(x(.55f), y(.78f)); lineTo(x(.45f), y(.78f)); lineTo(x(.45f), y(.55f)); close() }; line(Offset(x(.3f), y(.82f)), Offset(x(.7f), y(.82f))) }
        token.endsWith("tuition") || token.endsWith("exam") -> { path { moveTo(x(.18f), y(.35f)); lineTo(x(.5f), y(.18f)); lineTo(x(.82f), y(.35f)); lineTo(x(.5f), y(.52f)); close(); line(Offset(x(.3f), y(.47f)), Offset(x(.3f), y(.7f))); line(Offset(x(.3f), y(.7f)), Offset(x(.7f), y(.7f))); line(Offset(x(.7f), y(.7f)), Offset(x(.7f), y(.47f))) } }
        token.endsWith("redpacket") || token.endsWith("gift") -> { rect(x(.2f), y(.28f), x(.8f), y(.72f)); line(Offset(x(.5f), y(.28f)), Offset(x(.5f), y(.72f))); line(Offset(x(.2f), y(.48f)), Offset(x(.8f), y(.48f))) }
        token.endsWith("treat") -> { path { moveTo(x(.18f), y(.58f)); quadraticTo(x(.5f), y(.8f), x(.82f), y(.58f)); moveTo(x(.22f), y(.58f)); lineTo(x(.78f), y(.58f)) }; drawArc(c, 45f, 90f, false, Offset(x(.28f), y(.3f)), Size(x(.44f), y(.44f)), style = stroke) }
        token.endsWith("donate") -> { path { moveTo(x(.5f), y(.78f)); lineTo(x(.24f), y(.5f)); quadraticTo(x(.12f), y(.32f), x(.3f), y(.24f)); quadraticTo(x(.42f), y(.18f), x(.5f), y(.32f)); quadraticTo(x(.58f), y(.18f), x(.7f), y(.24f)); quadraticTo(x(.88f), y(.32f), x(.76f), y(.5f)); close() } }
        token.endsWith("mortgage") || token.endsWith("carloan") || token.endsWith("other") -> { rect(x(.2f), y(.3f), x(.8f), y(.75f)); line(Offset(x(.32f), y(.42f)), Offset(x(.68f), y(.42f))); line(Offset(x(.32f), y(.56f)), Offset(x(.58f), y(.56f))) }
        token.endsWith("out") -> { line(Offset(x(.5f), y(.2f)), Offset(x(.5f), y(.75f))); path { moveTo(x(.28f), y(.55f)); lineTo(x(.5f), y(.78f)); lineTo(x(.72f), y(.55f)) } }
        token.endsWith("in") -> { line(Offset(x(.5f), y(.78f)), Offset(x(.5f), y(.25f))); path { moveTo(x(.28f), y(.45f)); lineTo(x(.5f), y(.22f)); lineTo(x(.72f), y(.45f)) } }
        token.endsWith("uncategorized") -> { path { moveTo(x(.5f), y(.18f)); lineTo(x(.58f), y(.4f)); lineTo(x(.82f), y(.42f)); lineTo(x(.63f), y(.57f)); lineTo(x(.69f), y(.8f)); lineTo(x(.5f), y(.66f)); lineTo(x(.31f), y(.8f)); lineTo(x(.37f), y(.57f)); lineTo(x(.18f), y(.42f)); lineTo(x(.42f), y(.4f)); close() } }
        token.endsWith("fee") -> { rect(x(.25f), y(.18f), x(.75f), y(.82f)); line(Offset(x(.35f), y(.38f)), Offset(x(.65f), y(.38f))); line(Offset(x(.35f), y(.55f)), Offset(x(.65f), y(.55f))); line(Offset(x(.35f), y(.72f)), Offset(x(.55f), y(.72f))) }
        else -> { rect(x(.25f), y(.25f), x(.75f), y(.75f)); circle(x(.35f), y(.35f), x(.025f)); circle(x(.65f), y(.35f), x(.025f)); circle(x(.35f), y(.65f), x(.025f)); circle(x(.65f), y(.65f), x(.025f)) }
    }
}
