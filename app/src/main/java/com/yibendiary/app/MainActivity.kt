package com.yibendiary.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.floatingactionbutton.FloatingActionButton
import java.util.Calendar

class MainActivity : AppCompatActivity() {

    companion object {
        private const val REQUEST_IMPORT = 1001
    }

    private lateinit var db: DiaryDbHelper
    private var curYear = 0
    private var curMonth = 0
    private var curDay = 0

    private lateinit var tvYearMonth: TextView
    private lateinit var tvListTitle: TextView
    private lateinit var vpCalendar: ViewPager2
    private lateinit var rvDiary: RecyclerView
    private lateinit var mainRoot: android.view.ViewGroup
    private lateinit var diaryAdapter: DiaryAdapter
    private lateinit var fabAdd: FloatingActionButton
    private lateinit var calendarAdapter: CalendarPagerAdapter

    // ViewPager2 的锚点月（今天所在月，固定不变）
    private var anchorYear = 0
    private var anchorMonth = 0

    // 是否处于"显示隐藏日记"模式（true=只显示隐藏日记，false=只显示未隐藏日记）
    private var showHiddenMode = false

    // 背景色板（复用编辑页原版 16 色）
    private val bgColors = intArrayOf(
        Color.parseColor("#364655"), Color.parseColor("#2F5B7B"), Color.parseColor("#607D8B"),
        Color.parseColor("#222831"), Color.parseColor("#1B6194"), Color.parseColor("#48466D"),
        Color.parseColor("#1CB1C5"), Color.parseColor("#71C9CE"), Color.parseColor("#2AA576"),
        Color.parseColor("#D1865A"), Color.parseColor("#AD6061"), Color.parseColor("#95766C"),
        Color.parseColor("#FFFFFF"), Color.parseColor("#F8F8F8"), Color.parseColor("#D8E7E8"),
        Color.parseColor("#EDFFE0")
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        db = DiaryDbHelper(this)
        val cal = Calendar.getInstance()
        curYear = cal.get(Calendar.YEAR)
        curMonth = cal.get(Calendar.MONTH) + 1
        curDay = cal.get(Calendar.DAY_OF_MONTH)
        anchorYear = curYear
        anchorMonth = curMonth

        tvYearMonth = findViewById(R.id.tv_year_month)
        tvListTitle = findViewById(R.id.tv_list_title)
        vpCalendar = findViewById(R.id.vp_calendar)
        rvDiary = findViewById(R.id.rv_diary)
        mainRoot = findViewById(R.id.main_root)

        // 应用主页背景色
        applyMainBg()

        // ViewPager2 跟手翻页日历
        calendarAdapter = CalendarPagerAdapter(db, curYear, curMonth, curDay) { y, m, d ->
            onCalendarDayClick(y, m, d)
        }
        vpCalendar.adapter = calendarAdapter
        vpCalendar.setCurrentItem(CalendarPagerAdapter.START_POSITION, false)
        vpCalendar.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                val offset = position - CalendarPagerAdapter.START_POSITION
                val c = Calendar.getInstance().apply {
                    set(anchorYear, anchorMonth - 1, 1)
                    add(Calendar.MONTH, offset)
                }
                val y = c.get(Calendar.YEAR)
                val m = c.get(Calendar.MONTH) + 1
                // 只有翻到别的月才同步
                if (y != curYear || m != curMonth) {
                    curYear = y
                    curMonth = m
                    curDay = 1
                    refresh()
                }
            }
        })

        diaryAdapter = DiaryAdapter(emptyList(), { diary ->
            startActivity(Intent(this, DetailActivity::class.java)
                .putExtra("id", diary.id)
                .putExtra("hiddenMode", showHiddenMode))
        }, { diary ->
            showDiaryActionMenu(diary)
        })
        rvDiary.layoutManager = LinearLayoutManager(this)
        rvDiary.adapter = diaryAdapter

        fabAdd = findViewById(R.id.fab_add)

        findViewById<TextView>(R.id.tv_year_month).setOnClickListener { showMonthPicker() }
        findViewById<ImageView>(R.id.btn_menu).setOnClickListener { showHomeMenu() }
        fabAdd.setOnClickListener {
            startActivity(Intent(this, EditActivity::class.java).apply {
                putExtra("year", curYear)
                putExtra("month", curMonth)
                putExtra("day", curDay)
                putExtra("hiddenMode", showHiddenMode)
            })
        }

        // 滚动监听：用户手指拖动时收起 FAB，停止滚动后自动显示
        rvDiary.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                when (newState) {
                    RecyclerView.SCROLL_STATE_DRAGGING -> {
                        // 用户手指拖动时隐藏
                        if (fabAdd.isShown) fabAdd.hide()
                    }
                    RecyclerView.SCROLL_STATE_IDLE -> {
                        // 停止滚动后，延迟一小段重新显示 FAB
                        fabAdd.postDelayed({ if (!fabAdd.isShown) fabAdd.show() }, 300)
                    }
                }
            }
        })

        // 首次进入定位到当天
        refresh(curDay)
    }

    // 应用主页背景色（读全局背景色）
    private fun applyMainBg() {
        mainRoot.setBackgroundColor(AppPrefs.getBgColor(this))
    }

    // 首页选项菜单：字体 / 显示字数 / 导入导出 / 连续天数 / 自定义背景 / 显示隐藏日记 / 关于
    private fun showHomeMenu() {
        val wordCountLabel = if (AppPrefs.isShowWordCount(this)) "关闭显示字数" else "显示字数"
        val options = arrayOf(
            "字体", wordCountLabel, "导入导出", "连续天数", "自定义背景",
            if (showHiddenMode) "关闭隐藏日记" else "显示隐藏日记",
            "关于"
        )
        AlertDialog.Builder(this)
            .setTitle("选项")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> showFontDialog()
                    1 -> toggleWordCount()
                    2 -> showExportDialog()
                    3 -> showStreakDialog()
                    4 -> showMainBgPicker()
                    5 -> {
                        if (showHiddenMode) {
                            // 已在隐藏模式，直接关闭
                            showHiddenMode = false
                            refresh()
                        } else {
                            promptHiddenPassword()
                        }
                    }
                    6 -> showAboutDialog()
                }
            }
            .setNegativeButton("取消", null)
            .show()
    }

    // 关于：版本号 + 本次改动与修复说明
    private fun showAboutDialog() {
        val version = packageManager.getPackageInfo(packageName, 0).versionName
        val updateNote = "v1.0.1：修复编辑页点勾保存后继续编辑、再左右滑动时改动未保存的问题。\n" +
                "此前更新：新增按月导出与按月导入、对号保存后变灰、主页完全退出、日历红白圆环标记、显示字数跟随全局开关。"
        AlertDialog.Builder(this)
            .setTitle("关于一本日记")
            .setMessage("版本：$version\n作者：鸿\n\n$updateNote")
            .setPositiveButton("好的", null)
            .show()
    }

    // 切换"显示字数"全局开关（编辑页正文下方字数统计）
    private fun toggleWordCount() {
        val show = !AppPrefs.isShowWordCount(this)
        AppPrefs.setShowWordCount(this, show)
        Toast.makeText(this, if (show) "已开启字数统计" else "已关闭字数统计", Toast.LENGTH_SHORT).show()
    }

    // 显示隐藏日记：要求输入密码（4 位），输满自动校验，无需确认按钮
    private fun promptHiddenPassword() {
        val et = android.widget.EditText(this).apply {
            hint = "请输入 4 位密码"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD
            isFocusable = true
            isFocusableInTouchMode = true
            setSelection(text.length)
        }
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 16, 48, 8)
        }
        container.addView(et)

        val dialog = AlertDialog.Builder(this)
            .setTitle("显示隐藏日记")
            .setMessage("输入 4 位密码后自动进入隐藏日记。")
            .setView(container)
            .setNegativeButton("取消", null)
            .create()

        // 输满 4 位自动校验，正确即执行，无需确认按钮
        et.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                val pwd = s?.toString() ?: ""
                if (pwd.length == AppPrefs.HIDDEN_PASSWORD.length) {
                    if (pwd == AppPrefs.HIDDEN_PASSWORD) {
                        dialog.dismiss()
                        showHiddenMode = true
                        Toast.makeText(this@MainActivity, "已显示隐藏日记", Toast.LENGTH_SHORT).show()
                        refresh()
                    } else {
                        Toast.makeText(this@MainActivity, "密码错误", Toast.LENGTH_SHORT).show()
                        et.setText("")
                    }
                }
            }
        })
        dialog.show()

        // 弹出对话框后延迟聚焦并强制唤起输入法，用户可直接输入密码
        et.postDelayed({
            et.requestFocus()
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
            imm.showSoftInput(et, android.view.inputmethod.InputMethodManager.SHOW_FORCED)
        }, 200)
    }

    // 全局字体大小调节
    private fun showFontDialog() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER
            setPadding(32, 40, 32, 40)
        }
        var sizeSp = AppPrefs.getFontSize(this)
        val label = TextView(this).apply {
            text = sizeSp.toInt().toString()
            textSize = 32f
            gravity = android.view.Gravity.CENTER
            setTextColor(Color.parseColor("#333333"))
        }
        val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        label.layoutParams = lp

        fun updateLabel() { label.text = sizeSp.toInt().toString() }

        val btnMinus = TextView(this).apply {
            text = "A−"
            textSize = 34f
            setPadding(36, 16, 36, 16)
            setTextColor(Color.parseColor("#333333"))
            setOnClickListener {
                sizeSp = (sizeSp - 1f).coerceAtLeast(10f)
                updateLabel()
            }
        }
        val btnPlus = TextView(this).apply {
            text = "A+"
            textSize = 34f
            setPadding(36, 16, 36, 16)
            setTextColor(Color.parseColor("#333333"))
            setOnClickListener {
                sizeSp = (sizeSp + 1f).coerceAtMost(32f)
                updateLabel()
            }
        }
        box.addView(btnMinus)
        box.addView(label)
        box.addView(btnPlus)

        AlertDialog.Builder(this)
            .setTitle("字体大小")
            .setView(box)
            .setPositiveButton("完成") { _, _ ->
                AppPrefs.setFontSize(this, sizeSp)
                // 立即刷新日记列表卡片字号
                diaryAdapter.notifyDataSetChanged()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    // 显示连续记录天数
    private fun showStreakDialog() {
        val streak = calcStreak()
        AlertDialog.Builder(this)
            .setTitle("连续记录")
            .setMessage(if (streak > 0) "已连续记录 $streak 天" else "今天还没有记录，从今天开始吧")
            .setPositiveButton("好的", null)
            .show()
    }

    // 主页整体背景色选择
    private fun showMainBgPicker() {
        val grid = GridLayout(this).apply {
            columnCount = 4
            setPadding(24, 24, 24, 24)
        }
        for (c in bgColors) {
            val v = View(this).apply {
                background = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.RECTANGLE
                    cornerRadius = 16f
                    setColor(c)
                    if (c == Color.WHITE || c == Color.parseColor("#F8F8F8")) {
                        setStroke(2, Color.parseColor("#CCCCCC"))
                    }
                }
                setOnClickListener {
                    AppPrefs.setBgColor(this@MainActivity, c)
                    applyMainBg()
                    // 立即刷新日记列表卡片背景
                    diaryAdapter.notifyDataSetChanged()
                }
            }
            val lp = GridLayout.LayoutParams().apply {
                width = 0
                height = 160
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                setMargins(10, 10, 10, 10)
            }
            grid.addView(v, lp)
        }
        AlertDialog.Builder(this)
            .setTitle("自定义背景（主页）")
            .setView(grid)
            .setPositiveButton("完成", null)
            .show()
    }

    private fun onCalendarDayClick(year: Int, month: Int, day: Int) {
        curYear = year
        curMonth = month
        curDay = day
        // 更新日历选中日，让选中圆环移动到点击的日期
        calendarAdapter.selectedYear = year
        calendarAdapter.selectedMonth = month
        calendarAdapter.selectedDay = day
        // 刷新列表并定位到点击的那一天
        refresh(day)
        // 点击新日期后，编辑按钮应直接出现（无需再下滑）
        fabAdd.show()
    }

    // 长按日记项：删除 / 复制
    private fun showDiaryActionMenu(diary: Diary) {
        val options = arrayOf("复制", "删除")
        AlertDialog.Builder(this)
            .setTitle("日记操作")
            .setItems(options) { _, which ->
                if (which == 0) {
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("日记", diary.content))
                    Toast.makeText(this, "已复制", Toast.LENGTH_SHORT).show()
                } else {
                    AlertDialog.Builder(this)
                        .setTitle("删除日记")
                        .setMessage("确定要删除这篇日记吗？删除后无法恢复。")
                        .setPositiveButton("删除") { _, _ ->
                            // 记录删除前列表顶部显示的日期，删除后保持不动
                            val keepDay = currentTopDay()
                            db.delete(diary.id)
                            refresh(keepDay)
                        }
                        .setNegativeButton("取消", null)
                        .show()
                }
            }
            .setNegativeButton("取消", null)
            .show()
    }

    override fun onResume() {
        super.onResume()
        // 从编辑页返回时，定位到"上次编辑的那一天"，而不是默认 1 号
        val last = AppPrefs.getLastEditDate(this)
        if (last != null) {
            AppPrefs.clearLastEditDate(this)
            curYear = last.first
            curMonth = last.second
            curDay = last.third
            // 同步日历选中态和 ViewPager2 到该月
            calendarAdapter.selectedYear = curYear
            calendarAdapter.selectedMonth = curMonth
            calendarAdapter.selectedDay = curDay
            val now = Calendar.getInstance()
            val offsetMonths = (curYear - now.get(Calendar.YEAR)) * 12 + (curMonth - (now.get(Calendar.MONTH) + 1))
            vpCalendar.setCurrentItem(CalendarPagerAdapter.START_POSITION + offsetMonths, false)
            refresh(curDay)
        } else {
            refresh()
        }
    }

    // 主页按返回键：完全退出，不留后台任务
    override fun onBackPressed() {
        finishAffinity()
        finishAndRemoveTask()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_IMPORT && resultCode == RESULT_OK && data?.data != null) {
            val uri = data.data!!
            try {
                val text = contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                if (text == null) {
                    Toast.makeText(this, "读取文件失败", Toast.LENGTH_SHORT).show()
                    return
                }
                val count = parseAndImport(text)
                if (count > 0) {
                    Toast.makeText(this, "成功导入 $count 篇日记", Toast.LENGTH_LONG).show()
                    refresh()
                } else {
                    Toast.makeText(this, "文件中没有可导入的日记", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(this, "导入失败：${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // 解析 JSON 并批量插入，返回导入条数
    private fun parseAndImport(text: String): Int {
        val arr = org.json.JSONArray(text)
        var count = 0
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val year = o.getInt("year")
            val month = o.getInt("month")
            val day = o.getInt("day")
            val title = o.optString("title", "")
            val content = o.getString("content")
            val timeMillis = o.optLong("timeMillis", 0L)
            if (content.isNotBlank() || title.isNotBlank()) {
                db.insert(year, month, day, title, content, timeMillis)
                count++
            }
        }
        // 导入后立即去重，避免重复插入（按 日期+内容+时间 保留最早一条）
        val removed = db.deduplicate()
        if (removed > 0) {
            count -= removed
        }
        return count
    }

    private fun refresh(scrollToDay: Int? = null) {
        tvYearMonth.text = "${curYear}年${curMonth}月"
        refreshDiaryList(scrollToDay)
        // 刷新日历标记（写过日记的日期圆点、选中态）
        calendarAdapter.notifyDataSetChanged()
    }

    // 计算连续记录天数（从今天往前，连续每天都有日记的天数）
    private fun calcStreak(): Int {
        val dates = db.queryAllDates().map { "${it.first}-${it.second}-${it.third}" }.toHashSet()
        var streak = 0
        val cal = Calendar.getInstance()
        // 最多回查 366 天
        for (i in 0..365) {
            val key = "${cal.get(Calendar.YEAR)}-${cal.get(Calendar.MONTH) + 1}-${cal.get(Calendar.DAY_OF_MONTH)}"
            if (key in dates) {
                streak++
                cal.add(Calendar.DAY_OF_MONTH, -1)
            } else {
                break
            }
        }
        return streak
    }

    private fun refreshDiaryList(scrollToDay: Int? = null) {
        // 根据当前模式查询：隐藏模式只显示隐藏日记，正常模式只显示未隐藏日记
        val filter = if (showHiddenMode) 1 else 0
        val list = db.queryMonth(curYear, curMonth, filter)
        val prefix = if (showHiddenMode) "隐藏日记" else "${curYear}年${curMonth}月"
        tvListTitle.text = "$prefix (${list.size}篇)"
        diaryAdapter = DiaryAdapter(list, { diary ->
            startActivity(Intent(this, DetailActivity::class.java)
                .putExtra("id", diary.id)
                .putExtra("hiddenMode", showHiddenMode))
        }, { diary ->
            showDiaryActionMenu(diary)
        })
        rvDiary.adapter = diaryAdapter

        // 定位到指定日期：找到该日期的第一篇日记的 position，滚动到它（带顶部偏移）
        val targetDay = scrollToDay
        if (targetDay != null) {
            val pos = list.indexOfFirst { it.day >= targetDay }
            if (pos >= 0) {
                // 等 RecyclerView 完成布局后再滚动，否则定位会失效
                rvDiary.post {
                    (rvDiary.layoutManager as? LinearLayoutManager)?.scrollToPositionWithOffset(pos, 0)
                }
            }
        }
    }

    // 返回当前列表顶部第一个可见项的日期（用于删除后保持位置）
    private fun currentTopDay(): Int? {
        val lm = rvDiary.layoutManager as? LinearLayoutManager ?: return null
        val pos = lm.findFirstVisibleItemPosition()
        if (pos < 0 || pos == RecyclerView.NO_POSITION) return null
        return (rvDiary.adapter as? DiaryAdapter)?.itemAt(pos)?.day
    }

    // ===== 年月选择器 =====
    private fun showMonthPicker() {
        val view = layoutInflater.inflate(R.layout.dialog_month_picker, null)
        val tvYear = view.findViewById<TextView>(R.id.tv_year)
        val tvMonth = view.findViewById<TextView>(R.id.tv_month)
        val grid = view.findViewById<GridLayout>(R.id.grid_months)

        var selYear = curYear
        var selMonth = curMonth

        fun renderMonths() {
            tvYear.text = selYear.toString()
            tvMonth.text = "${selMonth}月"
            grid.removeAllViews()
            for (m in 1..12) {
                val tv = TextView(this).apply {
                    text = "${m}月"
                    textSize = 14f
                    gravity = android.view.Gravity.CENTER
                    setPadding(0, 16, 0, 16)
                    if (m == selMonth) {
                        setTextColor(android.graphics.Color.WHITE)
                        background = android.graphics.drawable.GradientDrawable().apply {
                            shape = android.graphics.drawable.GradientDrawable.OVAL
                            setColor(android.graphics.Color.parseColor("#3BB4C1"))
                        }
                    } else {
                        setTextColor(android.graphics.Color.parseColor("#333333"))
                        background = null
                    }
                    setOnClickListener {
                        selMonth = m
                        renderMonths()
                    }
                }
                val lp = GridLayout.LayoutParams().apply {
                    width = 0
                    height = GridLayout.LayoutParams.WRAP_CONTENT
                    columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                    setMargins(4, 4, 4, 4)
                }
                grid.addView(tv, lp)
            }
        }

        renderMonths()

        view.findViewById<TextView>(R.id.btn_year_prev).setOnClickListener {
            selYear--
            renderMonths()
        }
        view.findViewById<TextView>(R.id.btn_year_next).setOnClickListener {
            selYear++
            renderMonths()
        }

        val dialog = AlertDialog.Builder(this)
            .setView(view)
            .create()

        view.findViewById<TextView>(R.id.btn_cancel).setOnClickListener { dialog.dismiss() }
        view.findViewById<TextView>(R.id.btn_ok).setOnClickListener {
            curYear = selYear
            curMonth = selMonth
            curDay = 1
            dialog.dismiss()
            // 同步 ViewPager2 到选中月（计算相对今天所在月的月差）
            val now = Calendar.getInstance()
            val offsetMonths = (selYear - now.get(Calendar.YEAR)) * 12 + (selMonth - (now.get(Calendar.MONTH) + 1))
            vpCalendar.setCurrentItem(CalendarPagerAdapter.START_POSITION + offsetMonths, false)
            refresh()
        }

        dialog.show()
    }

    // ===== 导出 =====
    private fun showExportDialog() {
        val options = arrayOf("按月导入", "按月导出", "全部导入", "全部导出")
        AlertDialog.Builder(this)
            .setTitle("导入 / 导出")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> importDiaries()
                    1 -> exportMonth()
                    2 -> importDiaries()
                    3 -> exportAll()
                }
            }
            .setNegativeButton("取消", null)
            .show()
    }

    // 按月导出：列出所有有日记的月份，选一个导出为 JSON（可回导）
    private fun exportMonth() {
        val months = db.queryAllMonths()
        if (months.isEmpty()) {
            Toast.makeText(this, "还没有日记", Toast.LENGTH_SHORT).show()
            return
        }
        val labels = months.map { "${it.first}年${it.second}月" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("选择要导出的月份")
            .setItems(labels) { _, which ->
                val (year, month) = months[which]
                exportMonthToFile(year, month)
            }
            .setNegativeButton("取消", null)
            .show()
    }

    // 导出指定月份的日记为 JSON 文件
    private fun exportMonthToFile(year: Int, month: Int) {
        val list = db.queryMonth(year, month, hiddenFilter = 2)
        if (list.isEmpty()) {
            Toast.makeText(this, "${year}年${month}月没有日记", Toast.LENGTH_SHORT).show()
            return
        }
        val arr = org.json.JSONArray()
        for (d in list) {
            arr.put(
                org.json.JSONObject().apply {
                    put("year", d.year)
                    put("month", d.month)
                    put("day", d.day)
                    put("title", d.title)
                    put("content", d.content)
                    put("timeMillis", d.timeMillis)
                }
            )
        }
        saveToFile("一本日记_${year}年${month}月.json", arr.toString(2))
    }

    // 全部导出为 JSON 文件（可回导，字段完整）
    private fun exportAll() {
        val list = db.queryAllOrdered()
        if (list.isEmpty()) {
            Toast.makeText(this, "还没有日记", Toast.LENGTH_SHORT).show()
            return
        }
        val arr = org.json.JSONArray()
        for (d in list) {
            arr.put(
                org.json.JSONObject().apply {
                    put("year", d.year)
                    put("month", d.month)
                    put("day", d.day)
                    put("title", d.title)
                    put("content", d.content)
                    put("timeMillis", d.timeMillis)
                }
            )
        }
        saveToFile("一本日记_全部.json", arr.toString(2))
    }

    // 从 JSON 文件导入日记
    private fun importDiaries() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, false)
        }
        try {
            startActivityForResult(intent, REQUEST_IMPORT)
        } catch (e: Exception) {
            // 部分文件管理器不支持 type 过滤，退化为 */*
            val intent2 = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
            }
            startActivityForResult(intent2, REQUEST_IMPORT)
        }
    }


    // 导出文件到手机公共下载目录（Download），根据后缀自动匹配 MIME 类型
    private fun saveToFile(fileName: String, text: String) {
        try {
            val mime = if (fileName.endsWith(".json")) "application/json" else "text/plain"
            val contentValues = android.content.ContentValues().apply {
                put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(android.provider.MediaStore.MediaColumns.MIME_TYPE, mime)
                put(
                    android.provider.MediaStore.MediaColumns.RELATIVE_PATH,
                    android.os.Environment.DIRECTORY_DOWNLOADS
                )
            }
            val resolver = contentResolver
            val uri = resolver.insert(
                android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                contentValues
            )
            if (uri == null) {
                Toast.makeText(this, "导出失败", Toast.LENGTH_SHORT).show()
                return
            }
            resolver.openOutputStream(uri)?.use { os ->
                os.write(text.toByteArray(Charsets.UTF_8))
            }
            Toast.makeText(this, "已导出到下载目录：$fileName", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            Toast.makeText(this, "导出失败：${e.message}", Toast.LENGTH_SHORT).show()
        }
    }
}
