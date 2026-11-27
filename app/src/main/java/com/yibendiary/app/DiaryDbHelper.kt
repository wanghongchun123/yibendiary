package com.yibendiary.app

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class DiaryDbHelper(context: Context) : SQLiteOpenHelper(context, "diary.db", null, 4) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE diary (" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                    "year INTEGER NOT NULL," +
                    "month INTEGER NOT NULL," +
                    "day INTEGER NOT NULL," +
                    "title TEXT," +
                    "content TEXT NOT NULL," +
                    "timeMillis INTEGER NOT NULL," +
                    "hidden INTEGER NOT NULL DEFAULT 0," +
                    "bgColor INTEGER NOT NULL DEFAULT -2147483648," +
                    "bgImage BLOB)"
        )
        db.execSQL("CREATE INDEX idx_date ON diary(year, month, day)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE diary ADD COLUMN bgColor INTEGER NOT NULL DEFAULT -2147483648")
            db.execSQL("ALTER TABLE diary ADD COLUMN bgImage BLOB")
        }
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE diary ADD COLUMN title TEXT")
        }
        if (oldVersion < 4) {
            db.execSQL("ALTER TABLE diary ADD COLUMN hidden INTEGER NOT NULL DEFAULT 0")
        }
    }

    // 按年月查询日记列表
    // hiddenFilter: 0=只显示未隐藏(默认), 1=只显示隐藏, 2=全部
    fun queryMonth(year: Int, month: Int, hiddenFilter: Int = 0): List<Diary> {
        val db = readableDatabase
        val list = mutableListOf<Diary>()
        val where = when (hiddenFilter) {
            1 -> "year=? AND month=? AND hidden=1"
            2 -> "year=? AND month=?"
            else -> "year=? AND month=? AND hidden=0"
        }
        val c = db.query(
            "diary", null, where,
            arrayOf(year.toString(), month.toString()),
            null, null, "day ASC, timeMillis ASC"
        )
        while (c.moveToNext()) {
            list.add(readDiary(c))
        }
        c.close()
        return list
    }

    // 查询某一天的日记
    fun queryDay(year: Int, month: Int, day: Int, hiddenFilter: Int = 0): List<Diary> {
        val db = readableDatabase
        val list = mutableListOf<Diary>()
        val where = when (hiddenFilter) {
            1 -> "year=? AND month=? AND day=? AND hidden=1"
            2 -> "year=? AND month=? AND day=?"
            else -> "year=? AND month=? AND day=? AND hidden=0"
        }
        val c = db.query(
            "diary", null, where,
            arrayOf(year.toString(), month.toString(), day.toString()),
            null, null, "timeMillis ASC"
        )
        while (c.moveToNext()) {
            list.add(readDiary(c))
        }
        c.close()
        return list
    }

    // 查询某一年的日记
    fun queryYear(year: Int, hiddenFilter: Int = 0): List<Diary> {
        val db = readableDatabase
        val list = mutableListOf<Diary>()
        val where = when (hiddenFilter) {
            1 -> "year=? AND hidden=1"
            2 -> "year=?"
            else -> "year=? AND hidden=0"
        }
        val c = db.query(
            "diary", null, where,
            arrayOf(year.toString()),
            null, null, "month ASC, day ASC, timeMillis ASC"
        )
        while (c.moveToNext()) {
            list.add(readDiary(c))
        }
        c.close()
        return list
    }

    fun queryById(id: Long): Diary? {
        val db = readableDatabase
        val c = db.query("diary", null, "id=?", arrayOf(id.toString()), null, null, null)
        val d = if (c.moveToFirst()) readDiary(c) else null
        c.close()
        return d
    }

    // 查询所有有日记的日期（用于计算连续记录天数、详情页滑动；排除已隐藏）
    fun queryAllDates(): List<Triple<Int, Int, Int>> {
        val db = readableDatabase
        val list = mutableListOf<Triple<Int, Int, Int>>()
        val c = db.rawQuery("SELECT DISTINCT year, month, day FROM diary WHERE hidden=0 ORDER BY year, month, day", null)
        while (c.moveToNext()) {
            list.add(Triple(c.getInt(0), c.getInt(1), c.getInt(2)))
        }
        c.close()
        return list
    }

    // 查询所有有日记的年月（含隐藏日记，按月导出用），按年月升序去重
    fun queryAllMonths(): List<Pair<Int, Int>> {
        val db = readableDatabase
        val list = mutableListOf<Pair<Int, Int>>()
        val c = db.rawQuery("SELECT DISTINCT year, month FROM diary ORDER BY year, month", null)
        while (c.moveToNext()) {
            list.add(Pair(c.getInt(0), c.getInt(1)))
        }
        c.close()
        return list
    }

    // 按日期升序查询日记列表（详情页/编辑页滑动切换用）
    // includeHidden: false=只查未隐藏(默认), true=只查隐藏（各自在各自模式下滑动，互不跨越）
    fun queryAllOrdered(includeHidden: Boolean = false): List<Diary> {
        val db = readableDatabase
        val list = mutableListOf<Diary>()
        val where = if (includeHidden) "hidden=1" else "hidden=0"
        val c = db.query(
            "diary", null, where, null,
            null, null, "year ASC, month ASC, day ASC, timeMillis ASC"
        )
        while (c.moveToNext()) {
            list.add(readDiary(c))
        }
        c.close()
        return list
    }

    fun insert(
        year: Int, month: Int, day: Int, content: String, timeMillis: Long,
        bgColor: Int, bgImage: ByteArray?
    ): Long {
        val db = writableDatabase
        val v = ContentValues().apply {
            put("year", year)
            put("month", month)
            put("day", day)
            put("content", content)
            put("timeMillis", timeMillis)
            put("bgColor", bgColor)
            if (bgImage != null) put("bgImage", bgImage) else putNull("bgImage")
        }
        return db.insert("diary", null, v)
    }

    // 带标题重载
    fun insert(
        year: Int, month: Int, day: Int, title: String, content: String, timeMillis: Long
    ): Long {
        val db = writableDatabase
        val v = ContentValues().apply {
            put("year", year)
            put("month", month)
            put("day", day)
            put("title", title)
            put("content", content)
            put("timeMillis", timeMillis)
        }
        return db.insert("diary", null, v)
    }

    // 无背景参数重载：背景统一走全局设置，不再单篇存背景
    fun insert(year: Int, month: Int, day: Int, content: String, timeMillis: Long): Long =
        insert(year, month, day, content, timeMillis, Int.MIN_VALUE, null)

    fun update(id: Long, content: String, bgColor: Int, bgImage: ByteArray?) {
        val db = writableDatabase
        val v = ContentValues().apply {
            put("content", content)
            put("bgColor", bgColor)
            if (bgImage != null) put("bgImage", bgImage) else putNull("bgImage")
        }
        db.update("diary", v, "id=?", arrayOf(id.toString()))
    }

    // 带标题重载
    fun update(id: Long, title: String, content: String) {
        val db = writableDatabase
        val v = ContentValues().apply {
            put("title", title)
            put("content", content)
        }
        db.update("diary", v, "id=?", arrayOf(id.toString()))
    }

    // 无背景参数重载
    fun update(id: Long, content: String) =
        update(id, content, Int.MIN_VALUE, null)

    fun delete(id: Long) {
        val db = writableDatabase
        db.delete("diary", "id=?", arrayOf(id.toString()))
    }

    // 设置隐藏状态
    fun setHidden(id: Long, hidden: Boolean) {
        val db = writableDatabase
        val v = ContentValues().apply {
            put("hidden", if (hidden) 1 else 0)
        }
        db.update("diary", v, "id=?", arrayOf(id.toString()))
    }

    // 去重：按 日期+内容+时间 分组，每组只保留 id 最小的那条，删除其余重复项。返回删除的条数。
    fun deduplicate(): Int {
        val db = writableDatabase
        // 找出所有"存在更早重复记录"的 id（即同组内 id 不是最小的那条）
        val sql = """
            DELETE FROM diary WHERE id NOT IN (
                SELECT MIN(id) FROM diary
                GROUP BY year, month, day, content, timeMillis
            )
        """.trimIndent()
        db.beginTransaction()
        var deleted = 0
        try {
            deleted = db.compileStatement(sql).executeUpdateDelete()
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return deleted
    }

    private fun readDiary(c: android.database.Cursor): Diary {
        return Diary(
            id = c.getLong(c.getColumnIndexOrThrow("id")),
            year = c.getInt(c.getColumnIndexOrThrow("year")),
            month = c.getInt(c.getColumnIndexOrThrow("month")),
            day = c.getInt(c.getColumnIndexOrThrow("day")),
            title = c.getString(c.getColumnIndexOrThrow("title")) ?: "",
            content = c.getString(c.getColumnIndexOrThrow("content")),
            timeMillis = c.getLong(c.getColumnIndexOrThrow("timeMillis")),
            hidden = c.getInt(c.getColumnIndexOrThrow("hidden")) == 1,
            bgColor = c.getInt(c.getColumnIndexOrThrow("bgColor")),
            bgImage = c.getBlob(c.getColumnIndexOrThrow("bgImage"))
        )
    }
}
