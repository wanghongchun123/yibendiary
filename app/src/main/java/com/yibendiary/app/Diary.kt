package com.yibendiary.app

data class Diary(
    val id: Long,
    val year: Int,
    val month: Int,
    val day: Int,
    val content: String,
    val timeMillis: Long,
    val title: String = "",
    val hidden: Boolean = false,
    val bgColor: Int = Int.MIN_VALUE,
    val bgImage: ByteArray? = null
) {
    val timeText: String
        get() {
            val cal = java.util.Calendar.getInstance().apply { timeInMillis = timeMillis }
            return String.format("%02d:%02d", cal.get(java.util.Calendar.HOUR_OF_DAY), cal.get(java.util.Calendar.MINUTE))
        }
}
