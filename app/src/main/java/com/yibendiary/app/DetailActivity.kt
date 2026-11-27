package com.yibendiary.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.MotionEvent
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.floatingactionbutton.FloatingActionButton
import java.util.Calendar

class DetailActivity : AppCompatActivity() {

    private lateinit var db: DiaryDbHelper
    private var diaryId: Long = -1
    private var diary: Diary? = null
    private var hiddenMode = false   // 是否隐藏日记模式（决定滑动范围）

    // 全部日记（按时间排序），用于左右滑动切换
    private var allDiaries: List<Diary> = emptyList()

    private val weekNames = arrayOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_detail)

        db = DiaryDbHelper(this)
        diaryId = intent.getLongExtra("id", -1)
        hiddenMode = intent.getBooleanExtra("hiddenMode", false)

        loadDiary()
        syncWordCountVisibility()
    }

    override fun onResume() {
        super.onResume()
        // 从编辑页返回时刷新最新内容
        if (diaryId > 0) {
            loadDiary()
        }
        syncWordCountVisibility()
    }

    // 字数统计显示状态跟随全局开关（与编辑页一致）
    private fun syncWordCountVisibility() {
        val tv = findViewById<TextView>(R.id.tv_word_count)
        tv.visibility = if (AppPrefs.isShowWordCount(this)) android.view.View.VISIBLE else android.view.View.GONE
    }

    private fun loadDiary() {
        diary = db.queryById(diaryId)
        if (diary == null) {
            finish()
            return
        }
        allDiaries = db.queryAllOrdered(includeHidden = hiddenMode)
        render()
    }

    private fun render() {
        val d = diary ?: return
        val tvDayNum = findViewById<TextView>(R.id.tv_day_num)
        val tvDayInfo = findViewById<TextView>(R.id.tv_day_info)
        val tvTime = findViewById<TextView>(R.id.tv_time)
        val tvContent = findViewById<TextView>(R.id.tv_content)
        val tvTitle = findViewById<TextView>(R.id.tv_title)

        tvDayNum.text = String.format("%02d", d.day)
        val cal = Calendar.getInstance().apply { set(d.year, d.month - 1, d.day) }
        val week = weekNames[(cal.get(Calendar.DAY_OF_WEEK) + 5) % 7]
        tvDayInfo.text = "${d.month}月 / $week"
        tvTime.text = d.timeText
        tvContent.text = d.content
        // 字数统计
        findViewById<TextView>(R.id.tv_word_count).text = "${d.content.length} 字"
        // 标题：有标题显示，无标题隐藏
        if (d.title.isNotBlank()) {
            tvTitle.text = d.title
            tvTitle.visibility = android.view.View.VISIBLE
        } else {
            tvTitle.visibility = android.view.View.GONE
        }
        // 应用全局正文字号
        tvContent.textSize = AppPrefs.getFontSize(this)

        // 恢复背景（含白色等浅色背景下的深色文字）
        applyBg(d)

        findViewById<ImageView>(R.id.btn_back).setOnClickListener { finish() }

        findViewById<ImageView>(R.id.btn_copy).setOnClickListener {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("日记", d.content))
            Toast.makeText(this, "已复制", Toast.LENGTH_SHORT).show()
        }

        findViewById<ImageView>(R.id.btn_delete).setOnClickListener {
            // 点击直接删除，无需确认
            db.delete(diaryId)
            Toast.makeText(this, "已删除", Toast.LENGTH_SHORT).show()
            finish()
        }

        findViewById<FloatingActionButton>(R.id.fab_edit).setOnClickListener {
            startActivity(Intent(this, EditActivity::class.java).apply {
                putExtra("id", diaryId)
                putExtra("hiddenMode", hiddenMode)
            })
        }
    }

    // 左右滑动切换上一篇/下一篇（用 dispatchTouchEvent 在 Activity 层拦截，避免 ScrollView 吃掉事件）
    private var downX = 0f
    private var downY = 0f
    private var swiping = false

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        when (ev.action) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x
                downY = ev.y
                swiping = false
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = ev.x - downX
                val dy = ev.y - downY
                // 一旦检测到明显水平滑动，标记为滑动中
                if (!swiping && kotlin.math.abs(dx) > 30 && kotlin.math.abs(dx) > kotlin.math.abs(dy)) {
                    swiping = true
                }
            }
            MotionEvent.ACTION_UP -> {
                if (swiping) {
                    val dx = ev.x - downX
                    if (dx < -60) gotoNext()
                    else if (dx > 60) gotoPrev()
                    swiping = false
                    return true
                }
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun gotoPrev() {
        val idx = allDiaries.indexOfFirst { it.id == diaryId }
        if (idx <= 0) {
            Toast.makeText(this, "已经是第一篇", Toast.LENGTH_SHORT).show()
            return
        }
        diaryId = allDiaries[idx - 1].id
        diary = allDiaries[idx - 1]
        render()
    }

    private fun gotoNext() {
        val idx = allDiaries.indexOfFirst { it.id == diaryId }
        if (idx < 0 || idx >= allDiaries.size - 1) {
            Toast.makeText(this, "已经是最后一篇", Toast.LENGTH_SHORT).show()
            return
        }
        diaryId = allDiaries[idx + 1].id
        diary = allDiaries[idx + 1]
        render()
    }

    private fun applyBg(d: Diary) {
        val root = findViewById<android.widget.LinearLayout>(R.id.detail_root)
        val tvContent = findViewById<TextView>(R.id.tv_content)
        val tvDayNum = findViewById<TextView>(R.id.tv_day_num)
        val tvDayInfo = findViewById<TextView>(R.id.tv_day_info)
        val tvTime = findViewById<TextView>(R.id.tv_time)
        val btnBack = findViewById<ImageView>(R.id.btn_back)
        val btnCopy = findViewById<ImageView>(R.id.btn_copy)
        val btnDelete = findViewById<ImageView>(R.id.btn_delete)
        val headerLine = findViewById<android.view.View>(R.id.v_header_line)

        val darkIcon = android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#363847"))
        val lightIcon = android.content.res.ColorStateList.valueOf(android.graphics.Color.WHITE)

        // 全局背景色（统一由首页选项设置，不再用单篇背景）
        val bg = AppPrefs.getBgColor(this)
        root.background = android.graphics.drawable.ColorDrawable(bg)
        val light = AppPrefs.isLightColor(bg)
        setDetailTextColor(tvContent, tvDayNum, tvDayInfo, tvTime, light)
        setDetailIconColor(btnBack, btnCopy, btnDelete, if (light) darkIcon else lightIcon)
        // 标题颜色随背景深浅
        val tvTitle = findViewById<TextView>(R.id.tv_title)
        tvTitle.setTextColor(
            if (light) android.graphics.Color.parseColor("#1E1F27")
            else android.graphics.Color.WHITE
        )
        // 字数统计颜色随背景深浅
        findViewById<TextView>(R.id.tv_word_count).setTextColor(
            if (light) android.graphics.Color.parseColor("#757575")
            else android.graphics.Color.parseColor("#CCFFFFFF")
        )
        // 分隔线：浅色背景用浅灰，深色背景用半透明白
        headerLine.setBackgroundColor(
            if (light) android.graphics.Color.parseColor("#EEEEEE")
            else android.graphics.Color.parseColor("#CCFFFFFF")
        )
    }

    private fun setDetailTextColor(tvContent: TextView, tvDayNum: TextView, tvDayInfo: TextView, tvTime: TextView, light: Boolean) {
        if (light) {
            tvContent.setTextColor(android.graphics.Color.parseColor("#363847"))
            tvDayNum.setTextColor(android.graphics.Color.parseColor("#1E1F27"))
            tvDayInfo.setTextColor(android.graphics.Color.parseColor("#363847"))
            tvTime.setTextColor(android.graphics.Color.parseColor("#757575"))
        } else {
            tvContent.setTextColor(android.graphics.Color.WHITE)
            tvDayNum.setTextColor(android.graphics.Color.WHITE)
            tvDayInfo.setTextColor(android.graphics.Color.WHITE)
            tvTime.setTextColor(android.graphics.Color.parseColor("#CCFFFFFF"))
        }
    }

    private fun setDetailIconColor(btnBack: ImageView, btnCopy: ImageView, btnDelete: ImageView, color: android.content.res.ColorStateList) {
        btnBack.imageTintList = color
        btnCopy.imageTintList = color
        btnDelete.imageTintList = color
    }
}
