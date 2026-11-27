package com.yibendiary.app

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import java.util.Calendar

class EditActivity : AppCompatActivity() {

    private lateinit var db: DiaryDbHelper
    private var editId: Long = -1
    private var year = 0
    private var month = 0
    private var day = 0
    private var timeMillis = 0L
    private var saved = false

    private lateinit var etContent: EditText
    private lateinit var etTitle: EditText
    private lateinit var tvDayNum: TextView
    private lateinit var tvTime: TextView
    private lateinit var tvWordCount: TextView
    private lateinit var btnCheck: ImageView
    private var checkNormalTint: android.content.res.ColorStateList? = null
    private var isHidden = false
    private var showTitle = false     // 标题是否显示（默认隐藏，点勾选启用）
    private var hiddenMode = false    // 是否隐藏日记模式（决定左右滑动范围）

    // 正文字号（sp），读全局设置（在 applyContentSize 里从 AppPrefs 读取）

    // 逐字删除/反删除栈：记录被删除的字符（位置+内容），支持一个字一个字删除并恢复
    private data class UndoEntry(val index: Int, val text: String)
    private val deletedStack = ArrayDeque<UndoEntry>()   // 被删除的字，等待反删除恢复

    // 左右滑动切换：全部日记列表（按时间排序）+ 手势状态
    private var allDiaries: List<Diary> = emptyList()
    private var downX = 0f
    private var downY = 0f
    private var swiping = false

    private val weekNames = arrayOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_edit)

        db = DiaryDbHelper(this)
        etContent = findViewById(R.id.et_content)
        etTitle = findViewById(R.id.et_title)
        tvDayNum = findViewById(R.id.tv_day_num)
        tvTime = findViewById(R.id.tv_time)
        tvWordCount = findViewById(R.id.tv_word_count)
        btnCheck = findViewById(R.id.btn_check2)

        year = intent.getIntExtra("year", 0)
        month = intent.getIntExtra("month", 0)
        day = intent.getIntExtra("day", 0)
        editId = intent.getLongExtra("id", -1)
        hiddenMode = intent.getBooleanExtra("hiddenMode", false)

        // 加载当前模式下的日记列表（隐藏模式只加载隐藏日记，用于左右滑动切换）
        allDiaries = db.queryAllOrdered(includeHidden = hiddenMode)
        loadDiary()

        updateDateHeader()
        applyGlobalBg()
        applyContentSize()
        tvWordCount.text = "${etContent.text?.length ?: 0} 字"

        // 初始状态：标题框默认隐藏（除非已有标题），字数统计默认显示
        if (etTitle.text.toString().isNotBlank()) {
            showTitle = true
            etTitle.visibility = View.VISIBLE
        } else {
            showTitle = false
            etTitle.visibility = View.GONE
        }
        // 字数统计跟随全局开关（默认显示）
        syncWordCountVisibility()

        // 底部对勾 = 保存（停留原地，不返回首页）
        btnCheck.setOnClickListener { saveOnly() }
        // 顶栏三点菜单：标题 / 隐藏日记 / 显示字数
        findViewById<ImageView>(R.id.btn_more).setOnClickListener { showEditMenu() }
        // 加号：弹出添加视频/图片占位菜单
        findViewById<ImageView>(R.id.btn_add).setOnClickListener { showAddMenu() }
        // 日期按钮：弹日期选择
        findViewById<ImageView>(R.id.btn_date).setOnClickListener { showDatePicker() }
        findViewById<ImageView>(R.id.btn_undo).setOnClickListener { deleteChar() }
        findViewById<ImageView>(R.id.btn_redo).setOnClickListener { undeleteChar() }

        etContent.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                tvWordCount.text = "${s?.length ?: 0} 字"
                // 内容有改动，对号恢复彩色（表示有未保存改动）
                checkNormalTint?.let { btnCheck.imageTintList = it }
            }
        })

        // 自动弹出输入法
        etContent.postDelayed({
            etContent.requestFocus()
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showSoftInput(etContent, InputMethodManager.SHOW_IMPLICIT)
        }, 200)
    }

    override fun onBackPressed() {
        saveAndFinish()
    }

    override fun onResume() {
        super.onResume()
        // 从主页/详情页返回时刷新字数统计显示状态（跟随全局开关）
        syncWordCountVisibility()
        tvWordCount.text = "${etContent.text?.length ?: 0} 字"
    }

    // 字数统计显示状态跟随全局开关（默认显示）
    private fun syncWordCountVisibility() {
        tvWordCount.visibility = if (AppPrefs.isShowWordCount(this)) View.VISIBLE else View.GONE
    }

    // 加载当前 editId 对应的日记内容到界面（编辑已有 / 新建）
    private fun loadDiary() {
        if (editId > 0) {
            val d = db.queryById(editId)
            if (d != null) {
                year = d.year
                month = d.month
                day = d.day
                timeMillis = d.timeMillis
                isHidden = d.hidden
                etTitle.setText(d.title)
                etContent.setText(d.content)
                etContent.setSelection(d.content.length)
            }
        } else {
            timeMillis = System.currentTimeMillis()
        }
        // 同步标题显示状态
        showTitle = etTitle.text.toString().isNotBlank()
        etTitle.visibility = if (showTitle) View.VISIBLE else View.GONE
        // 清空删除/反删除栈（切换日记后旧栈失效）
        deletedStack.clear()
        // 刷新字数统计
        tvWordCount.text = "${etContent.text?.length ?: 0} 字"
    }

    // 左右滑动切换上一篇/下一篇（在 Activity 层拦截，避免 EditText 吃掉事件）
    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        when (ev.action) {
            android.view.MotionEvent.ACTION_DOWN -> {
                downX = ev.x
                downY = ev.y
                swiping = false
            }
            android.view.MotionEvent.ACTION_MOVE -> {
                val dx = ev.x - downX
                val dy = ev.y - downY
                if (!swiping && kotlin.math.abs(dx) > 30 && kotlin.math.abs(dx) > kotlin.math.abs(dy)) {
                    swiping = true
                }
            }
            android.view.MotionEvent.ACTION_UP -> {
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

    // 切换到上一篇日记（先自动保存当前内容）
    private fun gotoPrev() {
        // 滑动切换前无条件保存当前改动（含点勾保存后继续编辑的内容），再刷新列表
        saveCurrentContent()
        allDiaries = db.queryAllOrdered(includeHidden = hiddenMode)
        val curIdx = allDiaries.indexOfFirst { it.id == editId }
        if (curIdx <= 0) {
            android.widget.Toast.makeText(this, "已经是第一篇", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        switchToDiary(allDiaries[curIdx - 1])
    }

    // 切换到下一篇日记（先自动保存当前内容）
    private fun gotoNext() {
        // 滑动切换前无条件保存当前改动（含点勾保存后继续编辑的内容），再刷新列表
        saveCurrentContent()
        allDiaries = db.queryAllOrdered(includeHidden = hiddenMode)
        val curIdx = allDiaries.indexOfFirst { it.id == editId }
        if (curIdx < 0 || curIdx >= allDiaries.size - 1) {
            android.widget.Toast.makeText(this, "已经是最后一篇", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        switchToDiary(allDiaries[curIdx + 1])
    }

    // 切换到指定日记
    private fun switchToDiary(d: Diary) {
        editId = d.id
        year = d.year
        month = d.month
        day = d.day
        timeMillis = d.timeMillis
        isHidden = d.hidden
        etTitle.setText(d.title)
        etContent.setText(d.content)
        etContent.setSelection(d.content.length)
        showTitle = d.title.isNotBlank()
        etTitle.visibility = if (showTitle) View.VISIBLE else View.GONE
        deletedStack.clear()
        tvWordCount.text = "${d.content.length} 字"
        updateDateHeader()
        saved = false  // 重置保存标记，退出时正常保存新修改
    }

    // 仅保存当前内容（不退出），用于滑动切换前保存新建日记
    private fun saveCurrentContent() {
        val content = etContent.text.toString().trim()
        val title = etTitle.text.toString().trim()
        if (content.isEmpty() && title.isEmpty()) {
            // 空内容：不保存，保持 editId 不变（仍为 -1，无法定位）
            return
        }
        if (editId > 0) {
            db.update(editId, title, content)
        } else {
            editId = db.insert(year, month, day, title, content, timeMillis)
        }
    }

    private fun updateDateHeader() {
        // 对齐原版：日期 "11月6日"（MMM dd，不补零）+ 时间 "/ 16:02 周五 今天"（/ HH:mm E + 相对日期）
        tvDayNum.text = "${month}月${day}日"
        val cal = Calendar.getInstance().apply { set(year, month - 1, day) }
        val week = weekNames[(cal.get(Calendar.DAY_OF_WEEK) + 5) % 7]
        val t = Calendar.getInstance().apply { timeInMillis = timeMillis }
        val hm = String.format("%02d:%02d", t.get(Calendar.HOUR_OF_DAY), t.get(Calendar.MINUTE))
        // 相对日期：今天/昨天
        val rel = relativeDayText(year, month, day)
        tvTime.text = if (rel.isEmpty()) "/ $hm $week" else "/ $hm $week $rel"
    }

    // 计算与今天的天数差，返回"今天"/"昨天"/""（对齐原版 o4.e0.m1996）
    private fun relativeDayText(year: Int, month: Int, day: Int): String {
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply {
            set(year, month - 1, day, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val today = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val diffDays = ((today.timeInMillis - target.timeInMillis) / (1000L * 60 * 60 * 24)).toInt()
        return when (diffDays) {
            0 -> "今天"
            1 -> "昨天"
            else -> ""
        }
    }

    // 删除：优先删除光标前的整段时间戳[yyyy-MM-dd HH:mm]，否则删一个字（退格），记录到 deletedStack 供反删除恢复
    private fun deleteChar() {
        val text = etContent.text ?: return
        val sel = etContent.selectionStart
        if (sel <= 0) return

        // 检测光标前是否紧邻一个时间戳 [yyyy-MM-dd HH:mm]，是则整段删除
        val stampRegex = Regex("""\[\d{4}-\d{2}-\d{2} \d{2}:\d{2}]$""")
        val before = text.subSequence(0, sel).toString()
        val m = stampRegex.find(before)
        if (m != null) {
            val start = sel - m.value.length
            val deleted = m.value
            text.delete(start, sel)
            etContent.setSelection(start)
            deletedStack.addLast(UndoEntry(start, deleted))
            return
        }

        val char = text.subSequence(sel - 1, sel).toString()
        text.delete(sel - 1, sel)
        etContent.setSelection(sel - 1)
        deletedStack.addLast(UndoEntry(sel - 1, char))
    }

    // 反删除：恢复刚才删掉的最后一个字
    private fun undeleteChar() {
        if (deletedStack.isEmpty()) return
        val e = deletedStack.removeLast()
        val text = etContent.text ?: return
        val pos = e.index.coerceIn(0, text.length)
        text.insert(pos, e.text)
        etContent.setSelection(pos + e.text.length)
    }

    private fun applyContentSize() {
        etContent.textSize = AppPrefs.getFontSize(this)
    }

    // 应用全局背景色到编辑页（含顶栏/底部/文字/图标颜色深浅切换）
    private fun applyGlobalBg() {
        val bg = AppPrefs.getBgColor(this)
        val light = AppPrefs.isLightColor(bg)
        val textColor = if (light) Color.parseColor("#363847") else Color.WHITE
        val darkerColor = if (light) Color.parseColor("#1E1F27") else Color.WHITE
        val grayColor = if (light) Color.parseColor("#757575") else Color.parseColor("#CCFFFFFF")
        val hintColor = if (light) Color.parseColor("#99808080") else Color.parseColor("#88FFFFFF")
        val iconTint = android.content.res.ColorStateList.valueOf(textColor)

        // 根布局全局背景色
        findViewById<LinearLayout>(R.id.edit_root).setBackgroundColor(bg)

        // 正文文字
        etContent.setTextColor(textColor)
        etContent.setHintTextColor(hintColor)

        // 标题文字
        etTitle.setTextColor(darkerColor)
        etTitle.setHintTextColor(hintColor)

        // 日期文字
        tvDayNum.setTextColor(darkerColor)
        tvTime.setTextColor(grayColor)

        // 字数统计
        tvWordCount.setTextColor(grayColor)

        // 底部/顶栏图标
        findViewById<ImageView>(R.id.btn_undo).imageTintList = iconTint
        findViewById<ImageView>(R.id.btn_redo).imageTintList = iconTint
        btnCheck.imageTintList = iconTint
        checkNormalTint = iconTint
        findViewById<ImageView>(R.id.btn_add).imageTintList = iconTint
        findViewById<ImageView>(R.id.btn_date).imageTintList = iconTint
        findViewById<ImageView>(R.id.btn_more).imageTintList = iconTint
    }

    // 顶栏三点菜单：标题 / 隐藏日记 / 显示字数，每项后面直接带勾选框，点勾选切换，不弹确认对话框
    private fun showEditMenu() {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 8, 0, 8)
        }

        val dialog = AlertDialog.Builder(this)
            .setTitle("选项")
            .setView(container)
            .create()

        // 标题
        container.addView(buildMenuRow("标题", showTitle) { checked ->
            showTitle = checked
            if (checked) {
                etTitle.visibility = View.VISIBLE
                etTitle.requestFocus()
                val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
                imm.showSoftInput(etTitle, InputMethodManager.SHOW_IMPLICIT)
            } else {
                // 取消标题：清空标题内容并隐藏
                etTitle.setText("")
                etTitle.visibility = View.GONE
            }
            dialog.dismiss()
        })
        // 隐藏日记
        container.addView(buildMenuRow("隐藏日记", isHidden) { checked ->
            isHidden = checked
            // 若是尚未保存的新建日记，先保存拿到 id 再写隐藏状态
            if (editId <= 0) {
                val content = etContent.text.toString().trim()
                val title = etTitle.text.toString().trim()
                if (content.isNotEmpty() || title.isNotEmpty()) {
                    editId = db.insert(year, month, day, title, content, timeMillis)
                }
            }
            if (editId > 0) {
                db.setHidden(editId, isHidden)
            }
            dialog.dismiss()
        })

        dialog.show()
    }

    // 构建一行菜单：左侧文字 + 右侧勾选框（勾选框统一小尺寸，两行对齐）
    private fun buildMenuRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(24, 12, 24, 12)
            minimumHeight = 56
        }
        val tv = TextView(this).apply {
            text = label
            textSize = 16f
            setTextColor(Color.parseColor("#363847"))
        }
        row.addView(tv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val cb = android.widget.CheckBox(this).apply {
            isChecked = checked
            // 缩小勾选框（保留勾选图形，只等比缩小）
            scaleX = 0.8f
            scaleY = 0.8f
            setOnCheckedChangeListener { _, c -> onChange(c) }
        }
        row.addView(cb)
        return row
    }

    // 加号：十字形五宫格（中心图库 + 上相机/下画板/左视频/右录音）
    private fun showAddMenu() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16, 16, 16, 16)
        }

        // 上：相机
        val rowTop = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER
        }
        rowTop.addView(addMenuItem("相机", R.drawable.ic_camera) { openCamera() })

        // 中：视频(左) + 图库(中) + 录音(右)
        val rowMid = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER
        }
        rowMid.addView(addMenuItem("视频", R.drawable.ic_video) { openVideo() })
        rowMid.addView(addMenuItem("图库", R.drawable.ic_gallery, true) { openGallery() })
        rowMid.addView(addMenuItem("录音", R.drawable.ic_record) { openRecord() })

        // 下：画板
        val rowBottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER
        }
        rowBottom.addView(addMenuItem("画板", R.drawable.ic_sketch) { openSketch() })

        root.addView(rowTop)
        root.addView(rowMid)
        root.addView(rowBottom)

        AlertDialog.Builder(this)
            .setTitle("添加")
            .setView(root)
            .setNegativeButton("取消", null)
            .show()
    }

    // 构建单个菜单项（图标在上、文字在下竖排，图标 128dp，左右间距拉开）
    private fun addMenuItem(label: String, iconRes: Int, center: Boolean = false, onClick: () -> Unit): View {
        val item = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = android.view.Gravity.CENTER
            setPadding(32, 12, 32, 12)
            setOnClickListener { onClick() }
        }
        val img = ImageView(this).apply {
            setImageResource(iconRes)
            imageTintList = android.content.res.ColorStateList.valueOf(Color.parseColor("#3BB4C1"))
        }
        val lpImg = LinearLayout.LayoutParams(128, 128)
        lpImg.bottomMargin = 8
        item.addView(img, lpImg)
        val tv = TextView(this).apply {
            text = label
            textSize = 14f
            gravity = android.view.Gravity.CENTER
            setTextColor(Color.parseColor("#363847"))
        }
        item.addView(tv)
        item.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        return item
    }

    // 相机拍照（占位：系统相机）
    private fun openCamera() {
        android.widget.Toast.makeText(this, "相机功能开发中", android.widget.Toast.LENGTH_SHORT).show()
    }

    // 图库选图（占位：系统相册）
    private fun openGallery() {
        android.widget.Toast.makeText(this, "图库功能开发中", android.widget.Toast.LENGTH_SHORT).show()
    }

    // 视频（占位）
    private fun openVideo() {
        android.widget.Toast.makeText(this, "视频功能开发中", android.widget.Toast.LENGTH_SHORT).show()
    }

    // 录音（占位）
    private fun openRecord() {
        android.widget.Toast.makeText(this, "录音功能开发中", android.widget.Toast.LENGTH_SHORT).show()
    }

    // 画板（占位）
    private fun openSketch() {
        android.widget.Toast.makeText(this, "画板功能开发中", android.widget.Toast.LENGTH_SHORT).show()
    }

    // 日期按钮：在正文光标处插入"空行 + 右侧对齐的时间戳 [yyyy-MM-dd HH:mm]"
    private fun showDatePicker() {
        val now = Calendar.getInstance()
        val stamp = String.format(
            "[%04d-%02d-%02d %02d:%02d]",
            now.get(Calendar.YEAR),
            now.get(Calendar.MONTH) + 1,
            now.get(Calendar.DAY_OF_MONTH),
            now.get(Calendar.HOUR_OF_DAY),
            now.get(Calendar.MINUTE)
        )
        // 空行 + 时间戳（时间戳前用空格推到右侧，近似右对齐）
        val insertText = "\n\n" + stamp
        val sel = etContent.selectionStart
        etContent.text.insert(sel, insertText)
        etContent.setSelection(sel + insertText.length)
    }

    // 保存但不退出（对勾按钮：停留原地，不收起输入法，可继续编辑）
    private fun saveOnly() {
        val content = etContent.text.toString().trim()
        val title = etTitle.text.toString().trim()
        if (content.isEmpty() && title.isEmpty()) {
            android.widget.Toast.makeText(this, "内容为空，未保存", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        if (editId > 0) {
            db.update(editId, title, content)
        } else {
            editId = db.insert(year, month, day, title, content, timeMillis)
        }
        // 保存成功，对号变灰表示已保存
        btnCheck.imageTintList = android.content.res.ColorStateList.valueOf(Color.parseColor("#999999"))
        android.widget.Toast.makeText(this, "已保存", android.widget.Toast.LENGTH_SHORT).show()
    }

    // 退出即自动保存（先收键盘，避免一次返回被系统用来收键盘）
    private fun saveAndFinish() {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(etContent.windowToken, 0)
        if (saved) {
            exitToMain()
            return
        }
        saved = true
        val content = etContent.text.toString().trim()
        val title = etTitle.text.toString().trim()
        if (content.isEmpty() && title.isEmpty()) {
            // 空内容：若是编辑已有日记，保留原内容；若是新建，直接放弃
            if (editId > 0) {
                val d = db.queryById(editId)
                if (d != null) {
                    db.update(editId, d.title, d.content)
                }
            }
            exitToMain()
            return
        }
        if (editId > 0) {
            db.update(editId, title, content)
        } else {
            db.insert(year, month, day, title, content, timeMillis)
        }
        exitToMain()
    }

    // 退出时直接回到主界面（清空详情页/编辑页中间层，一次返回到底），并记录编辑日期供首页定位
    private fun exitToMain() {
        // 记录本次编辑的日期，首页 onResume 据此定位
        AppPrefs.setLastEditDate(this, year, month, day)
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        startActivity(intent)
        finish()
    }
}
