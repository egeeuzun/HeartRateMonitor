package me.ecogaming.heartratemonitor.history

import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView

/** Shows a single existing view, e.g. as header of a list. */
class SingleViewAdapter(private val view: View) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    override fun getItemCount() = 1

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder =
        object : RecyclerView.ViewHolder(view) {}.apply { setIsRecyclable(false) }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {}
}
