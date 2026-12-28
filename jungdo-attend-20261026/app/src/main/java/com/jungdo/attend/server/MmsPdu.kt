package com.jungdo.attend.server

import java.io.ByteArrayOutputStream

/**
 * 사진 문자(MMS) 한 통을 통신사가 읽는 모양(m-send-req)으로 만들어요. 받는 사람은 늘 한 명 (다른 학부모 번호가 보이지 않게)
 * 사진이 위, 글이 아래. 안드로이드 기능을 안 써서 PC 에서도 시험할 수 있어요
 */
object MmsPdu {
    fun build(phone: String, text: String, jpeg: ByteArray, txId: String, nowMs: Long): ByteArray {
        val o = ByteArrayOutputStream()
        o.write(0x8C); o.write(0x80)                                    // 보내기
        o.write(0x98); o.text(txId)
        o.write(0x8D); o.write(0x92)                                    // MMS 1.2
        o.write(0x85); o.longInt(nowMs / 1000)
        o.write(0x89); o.write(1); o.write(0x81)                        // 보내는 번호는 통신사가 넣음
        o.write(0x97); o.block { write(0xEA); text("$phone/TYPE=PLMN") } // 받는 번호
        o.write(0x8A); o.write(0x80)                                    // 개인 문자
        o.write(0x88); o.block { write(0x81); longInt(7L * 86_400) }    // 7일 동안 전달 시도
        o.write(0x8F); o.write(0x81)
        o.write(0x86); o.write(0x81)
        o.write(0x90); o.write(0x81)
        o.write(0x84); o.block { write(0xB3); write(0x8A); text("<smil>"); write(0x89); text("application/smil") }

        val hasText = text.isNotBlank()
        val smil = "<smil><head><layout><root-layout width=\"320px\" height=\"480px\"/>" +
            "<region id=\"Image\" left=\"0\" top=\"0\" width=\"320px\" height=\"320px\" fit=\"meet\"/>" +
            (if (hasText) "<region id=\"Text\" left=\"0\" top=\"320\" width=\"320px\" height=\"160px\" fit=\"scroll\"/>" else "") +
            "</layout></head><body><par dur=\"5000ms\"><img src=\"photo.jpg\" region=\"Image\"/>" +
            (if (hasText) "<text src=\"text.txt\" region=\"Text\"/>" else "") + "</par></body></smil>"
        o.uintvar(if (hasText) 3 else 2)
        o.part("application/smil", null, "smil", "smil.xml", smil.toByteArray(Charsets.UTF_8))
        o.part(null, 0x9E, "photo", "photo.jpg", jpeg)                  // image/jpeg
        if (hasText) o.part(null, 0x83, "text", "text.txt", text.toByteArray(Charsets.UTF_8), utf8 = true) // text/plain
        return o.toByteArray()
    }

    /** 통신사 응답(m-send-conf)의 결과값. 0x80 이면 받아 줌, 못 읽으면 null */
    fun responseStatus(b: ByteArray): Int? {
        var i = 0
        while (i + 1 < b.size) {
            val h = b[i].toInt() and 0xFF; val v = b[i + 1].toInt() and 0xFF
            when (h) {
                0x92 -> return v
                0x8C, 0x8D -> i += 2
                0x98 -> { i++; while (i < b.size && b[i].toInt() != 0) i++; i++ }
                else -> return null
            }
        }
        return null
    }

    private fun ByteArrayOutputStream.part(ctText: String?, ctCode: Int?, id: String, name: String, data: ByteArray, utf8: Boolean = false) {
        val h = ByteArrayOutputStream()
        h.block {
            if (ctCode != null) write(ctCode) else text(ctText!!)
            write(0x85); text(name)
            if (utf8) { write(0x81); write(0xEA) }
        }
        h.write(0xC0); h.write(0x22); h.text("<$id>")
        h.write(0x8E); h.text(name)
        uintvar(h.size()); uintvar(data.size)
        write(h.toByteArray()); write(data)
    }

    private fun ByteArrayOutputStream.text(s: String) { write(s.toByteArray(Charsets.UTF_8)); write(0) }

    private fun ByteArrayOutputStream.uintvar(v: Int) {
        var shift = 28
        while (shift > 0 && (v ushr shift) == 0) shift -= 7
        while (shift > 0) { write(((v ushr shift) and 0x7F) or 0x80); shift -= 7 }
        write(v and 0x7F)
    }

    private fun ByteArrayOutputStream.longInt(v: Long) {
        var n = 1; while (n < 8 && (v ushr (8 * n)) != 0L) n++
        write(n); for (i in n - 1 downTo 0) write(((v ushr (8 * i)) and 0xFF).toInt())
    }

    private fun ByteArrayOutputStream.block(f: ByteArrayOutputStream.() -> Unit) {
        val b = ByteArrayOutputStream().apply(f)
        if (b.size() < 31) write(b.size()) else { write(31); uintvar(b.size()) }
        write(b.toByteArray())
    }
}
