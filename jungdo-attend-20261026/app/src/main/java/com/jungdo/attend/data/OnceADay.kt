package com.jungdo.attend.data

import android.content.Context

/**
 * 12/30 키오스크 하루 한 번: 카드팩 · 옷 뽑기는 아이마다 하루에 한 번만 들어감 (종호 님: "계속 그것만 하느라 애들이 안 비킴")
 * 이 기기에만 적어 둠. 자정이 지나면 새로. 관장님 0714 는 시험용이라 계속 됨
 */
object OnceADay {
    const val MSG = "오늘은 한 번 했어요. 내일 또 할 수 있어요"
    /** 보관함 탭 번호 → 하루 한 번으로 묶는 이름 (없으면 제한 없음) */
    fun keyOf(tab: Int): String? = when (tab) { 6 -> "card"; 2 -> "dress"; else -> null }

    private fun sp(ctx: Context) = ctx.getSharedPreferences("jungdo_once", Context.MODE_PRIVATE)
    private fun set(ctx: Context): Set<String> = sp(ctx).getString("d", "").orEmpty().split('|').let { if (it.size == 2 && it[0] == Repo.today()) it[1].split(',').toSet() else emptySet() }

    fun used(ctx: Context, s: Student, tab: Int): Boolean {
        val k = keyOf(tab) ?: return false
        return s.name.trim() != "유종호" && "$k:${s.id}" in set(ctx)
    }

    fun mark(ctx: Context, s: Student, tab: Int) {
        val k = keyOf(tab) ?: return
        sp(ctx).edit().putString("d", Repo.today() + "|" + (set(ctx).filter { it.isNotBlank() } + "$k:${s.id}").joinToString(",")).apply()
    }
}
