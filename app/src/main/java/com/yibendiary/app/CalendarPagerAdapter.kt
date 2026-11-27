package com.yibendiary.app

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.util.Calendar

/**
 * ViewPager2 的日历页适配器：每页是一个月的完整日历（星期表头 + 日期网格）。
 * 支持无限前后翻月（用 Int.MAX_VALUE/2 作起始锚点，向前后各扩），实现跟手翻页。
 */
class CalendarPagerAdapter(
    private val db: DiaryDbHelper,
    private val todayYear: Int,
    private val todayMonth: Int,
    private val todayDay: Int,
    private val onDayClick: (Int, Int, Int) -> Unit
) : RecyclerView.Adapter<CalendarPagerAdapter.MonthVH>() {

    companion object {
        val START_POSITION = Int.MAX_VALUE / 2
    }

    // 当前选中日（默认今天），点击日期后更新，驱动日历选中圆环移动
    var selectedDay: Int = todayDay
    var selectedMonth: Int = todayMonth
    var selectedYear: Int = todayYear

    class MonthVH(view: View) : RecyclerView.ViewHolder(view) {
        val rvMonthGrid: RecyclerView = view.findViewById(R.id.rv_month_grid)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MonthVH {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.month_calendar_item, parent, false)
        return MonthVH(v)
    }

    override fun getItemCount() = Int.MAX_VALUE

    override fun onBindViewHolder(holder: MonthVH, position: Int) {
        val offset = position - START_POSITION
        // 由锚点月（今天所在月）推算出该页的年月
        val cal = Calendar.getInstance().apply {
            set(todayYear, todayMonth - 1, 1)
            add(Calendar.MONTH, offset)
        }
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1

        val cells = buildCells(year, month)

        // 只有当前选中月才传选中日，其余月不显示选中圆环
        val selDay = if (year == selectedYear && month == selectedMonth) selectedDay else -1
        holder.rvMonthGrid.layoutManager = GridLayoutManager(holder.itemView.context, 7)
        holder.rvMonthGrid.adapter = CalendarAdapter(cells, selDay) { cell ->
            onDayClick(cell.year, cell.month, cell.day)
        }
    }

    private fun buildCells(year: Int, month: Int): List<CalendarCell> {
        val cells = mutableListOf<CalendarCell>()
        val firstDay = Calendar.getInstance().apply { set(year, month - 1, 1) }
        val daysInMonth = firstDay.getActualMaximum(Calendar.DAY_OF_MONTH)
        // 周一为一周开始：周一=0
        val startOffset = (firstDay.get(Calendar.DAY_OF_WEEK) + 5) % 7

        // 上月末尾填补
        val prevMonthDays = Calendar.getInstance().apply {
            set(year, month - 2, 1)
        }.getActualMaximum(Calendar.DAY_OF_MONTH)
        for (i in startOffset - 1 downTo 0) {
            cells.add(CalendarCell(year, month - 1, prevMonthDays - i, false, false))
        }

        // 当月
        val monthDiaries = db.queryMonth(year, month)
        val diaryDays = monthDiaries.map { it.day }.toHashSet()
        for (d in 1..daysInMonth) {
            cells.add(CalendarCell(year, month, d, true, d in diaryDays))
        }

        // 下月开头填补（补满整周）
        val remainder = cells.size % 7
        if (remainder != 0) {
            for (d in 1..(7 - remainder)) {
                cells.add(CalendarCell(year, month + 1, d, false, false))
            }
        }
        return cells
    }
}
