package com.amine.streamtv

import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class SimpleAdapter<T>(
    private var items: List<T>,
    private val label: (T) -> String,
    private val onClick: (Int, T) -> Unit
) : RecyclerView.Adapter<SimpleAdapter.VH>() {

    class VH(val tv: TextView) : RecyclerView.ViewHolder(tv)

    fun update(newItems: List<T>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_row, parent, false) as TextView)

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        holder.tv.text = label(item)
        holder.tv.setOnClickListener { onClick(holder.bindingAdapterPosition, item) }
    }

    override fun getItemCount() = items.size
}
