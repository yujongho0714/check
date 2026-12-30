package com.jungdo.attend.data

import android.content.Context

/**
 * 12/30 키오스크 하루 한 번 뽑기: 카드팩 · 옷 뽑기는 아이마다 각각 하루에 한 번만. 구경(도감 · 내 카드)은 언제든 됨
 * 종호 님: "계속 그것만 하느라 애들이 안 비킴" · "구경은 가능" · "Qr 찍은 건 제한 없음"(폰에서는 이 코드를 안 씀)
 * 이 기기에만 적어 둠. 자정이 지나면 새로. 관장님 0714 는 시험용이라 계속 됨
 */
object OnceADay {
    const val CARD = "card"
    const val DRESS = "dress"
    const val MSG = "오늘은 뽑았어요. 내일 또 뽑을 수 있어요"

    private fun sp(ctx: Context) = ctx.getSharedPreferences("jungdo_once", Context.MODE_PRIVATE)
    private fun set(ctx: Context): Set<String> = sp(ctx).getString("p", "").orEmpty().split('|').let { if (it.size == 2 && it[0] == Repo.today()) it[1].split(',').filter(String::isNotBlank).toSet() else emptySet() }

    fun canPull(ctx: Context, s: Student, what: String): Boolean = s.name.trim() == "유종호" || "$what:${s.id}" !in set(ctx)

    @Synchronized fun pulled(ctx: Context, s: Student, what: String) {
        sp(ctx).edit().putString("p", Repo.today() + "|" + (set(ctx) + "$what:${s.id}").joinToString(",")).commit()
    }
}
