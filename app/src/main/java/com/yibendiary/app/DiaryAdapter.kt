package com.yibendiary.app

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import java.util.Calendar

class DiaryAdapter(
    private val items: List<Diary>,
    private val onClick: (Diary) -> Unit,
    private val onLongClick: (Diary) -> Unit
) : RecyclerView.Adapter<DiaryAdapter.VH>() {

    private val weekNames = arrayOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val root: View = view.findViewById(R.id.item_diary_root)
        val card: androidx.cardview.widget.CardView = view.findViewById(R.id.card)
        val tvDayNum: TextView = view.findViewById(R.id.tv_day_num)
        val tvDayInfo: TextView = view.findViewById(R.id.tv_day_info)
        val tvTitle: TextView = view.findViewById(R.id.tv_title)
        val tvContent: TextView = view.findViewById(R.id.tv_content)
        val tvTime: TextView = view.findViewById(R.id.tv_time)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_diary, parent, false)
        return VH(v)
    }

    override fun getItemCount() = items.size

    // 获取指定位置的日记（供外部定位/查询用）
    fun itemAt(position: Int): Diary? = items.getOrNull(position)

    override fun onBindViewHolder(holder: VH, position: Int) {
        val d = items[position]
        holder.tvDayNum.text = String.format("%02d", d.day)
        val cal = Calendar.getInstance().apply { set(d.year, d.month - 1, d.day) }
        val week = weekNames[(cal.get(Calendar.DAY_OF_WEEK) + 5) % 7]
        holder.tvDayInfo.text = "${d.month}月/$week"
        // 标题：有标题显示，无标题隐藏
        if (d.title.isNotBlank()) {
            holder.tvTitle.text = d.title
            holder.tvTitle.visibility = View.VISIBLE
        } else {
            holder.tvTitle.visibility = View.GONE
        }
        holder.tvContent.text = d.content.trim()
        holder.tvTime.text = d.timeText
        holder.root.setOnClickListener { onClick(d) }
        holder.root.setOnLongClickListener { onLongClick(d); true }
        applyBg(holder)
    }

    // 根据全局背景色，设置主页卡片背景与文字颜色（与编辑页、详情页一致）
    private fun applyBg(holder: VH) {
        val darkText = android.graphics.Color.parseColor("#363847")
        val darkerText = android.graphics.Color.parseColor("#1E1F27")
        val grayText = android.graphics.Color.parseColor("#757575")
        val bg = AppPrefs.getBgColor(holder.itemView.context)
        holder.card.setCardBackgroundColor(bg)
        if (AppPrefs.isLightColor(bg)) {
            holder.tvTitle.setTextColor(darkerText)
            holder.tvContent.setTextColor(darkText)
            holder.tvTime.setTextColor(grayText)
        } else {
            holder.tvTitle.setTextColor(android.graphics.Color.WHITE)
            holder.tvContent.setTextColor(android.graphics.Color.WHITE)
            holder.tvTime.setTextColor(android.graphics.Color.parseColor("#CCFFFFFF"))
        }
        // 应用全局正文字号
        holder.tvContent.textSize = AppPrefs.getFontSize(holder.itemView.context)
    }
}
