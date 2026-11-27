package com.yibendiary.app

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import java.util.Calendar

class CalendarAdapter(
    private val cells: List<CalendarCell>,
    private val selectedDay: Int,
    private val onClick: (CalendarCell) -> Unit
) : RecyclerView.Adapter<CalendarAdapter.VH>() {

    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val root: View = view.findViewById(R.id.item_calendar_root)
        val tvDay: TextView = view.findViewById(R.id.tv_day)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_calendar, parent, false)
        return VH(v)
    }

    override fun getItemCount() = cells.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val cell = cells[position]
        if (!cell.inMonth) {
            holder.tvDay.visibility = View.INVISIBLE
            holder.root.setOnClickListener(null)
            holder.root.background = null
            return
        }
        holder.tvDay.visibility = View.VISIBLE
        holder.tvDay.text = cell.day.toString()

        val today = Calendar.getInstance()
        val isToday = cell.year == today.get(Calendar.YEAR) &&
                cell.month == today.get(Calendar.MONTH) + 1 &&
                cell.day == today.get(Calendar.DAY_OF_MONTH)

        val isSelected = cell.day == selectedDay && selectedDay >= 0

        // 标记区分：
        // 今天且选中 = 红白双层圆环（外层白 3dp + 内层红 2dp）+ 白字
        // 今天（未选中）= 白色空心圆环 + 白字
        // 手动选中 = 红色空心圆环 + 白字
        // 写过日记 = 深青实心圆 + 白字
        when {
            isToday && isSelected -> {
                holder.tvDay.background = RedWhiteRingDrawable()
                holder.tvDay.setTextColor(Color.WHITE)
            }
            isToday -> {
                val strokeW = (3 * holder.itemView.resources.displayMetrics.density).toInt()
                val bg = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setStroke(strokeW, Color.WHITE)
                    setColor(Color.TRANSPARENT)
                }
                holder.tvDay.background = bg
                holder.tvDay.setTextColor(Color.WHITE)
            }
            isSelected -> {
                val strokeW = (3 * holder.itemView.resources.displayMetrics.density).toInt()
                val bg = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setStroke(strokeW, Color.parseColor("#E53935"))
                    setColor(Color.TRANSPARENT)
                }
                holder.tvDay.background = bg
                holder.tvDay.setTextColor(Color.WHITE)
            }
            cell.hasDiary -> {
                val bg = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setColor(Color.parseColor("#069EAF"))
                }
                holder.tvDay.background = bg
                holder.tvDay.setTextColor(Color.WHITE)
            }
            else -> {
                holder.tvDay.background = null
                holder.tvDay.setTextColor(Color.WHITE)
            }
        }

        holder.root.background = null
        holder.root.setOnClickListener { onClick(cell) }
    }

}

data class CalendarCell(
    val year: Int,
    val month: Int,
    val day: Int,
    val inMonth: Boolean,
    val hasDiary: Boolean
)
