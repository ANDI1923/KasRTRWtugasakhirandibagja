package id.tugasakhirandi.com

import android.animation.ValueAnimator
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import id.tugasakhirandi.com.databinding.FragmentListBinding
import id.tugasakhirandi.com.databinding.ItemSkeletonBinding
import org.json.JSONObject

/** Panggil API hanya jika fragment masih hidup (menghindari crash saat layar sudah ditutup). */
fun Fragment.api(method: String, path: String, body: JSONObject? = null, cb: (Resp) -> Unit) {
    Api.call(method, path, body) { r -> if (isAdded && view != null) cb(r) }
}

val Fragment.isRt: Boolean get() = Session.isRt(requireContext())
fun Fragment.main(): MainActivity? = activity as? MainActivity
fun Fragment.toast(msg: String) {
    context?.let { Toast.makeText(it, msg, Toast.LENGTH_LONG).show() }
}

/** Dasar semua layar berbentuk daftar: skeleton loading, state kosong/error, FAB, header opsional. */
abstract class ListFragment : Fragment() {

    protected var vb: FragmentListBinding? = null
    protected val adapter = RowAdapter(onClick = { onRow(it) }, onLong = { onRowLong(it) })
    private var hasData = false
    private var pulse: ValueAnimator? = null

    protected open val fabVisible: Boolean get() = false
    protected open val emptyText: String get() = "Belum ada data"

    abstract fun load()
    open fun onRow(r: Row) {}
    open fun onRowLong(r: Row) {}
    open fun onFab() {}
    open fun buildHeader(): View? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        val b = FragmentListBinding.inflate(inflater, container, false)
        vb = b
        b.rv.layoutManager = LinearLayoutManager(requireContext())
        b.rv.adapter = adapter
        b.fab.visibility = if (fabVisible) View.VISIBLE else View.GONE
        b.fab.setOnClickListener { onFab() }
        Anim.pressable(b.fab)
        b.btnRetry.setOnClickListener { load() }
        val h = buildHeader()
        if (h != null) {
            b.headerBox.addView(h, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            b.headerBox.visibility = View.VISIBLE
        }
        return b.root
    }

    override fun onResume() {
        super.onResume()
        load()
    }

    override fun onDestroyView() {
        pulse?.cancel()
        pulse = null
        vb = null
        hasData = false
        super.onDestroyView()
    }

    protected fun showLoading() {
        val b = vb ?: return
        b.stateBox.visibility = View.GONE
        if (hasData) return
        if (b.skeletonBox.childCount == 0) {
            repeat(5) { ItemSkeletonBinding.inflate(layoutInflater, b.skeletonBox, true) }
        }
        b.skeletonBox.visibility = View.VISIBLE
        if (pulse == null) pulse = Anim.pulse(b.skeletonBox)
    }

    private fun stopSkeleton() {
        val b = vb ?: return
        pulse?.cancel()
        pulse = null
        b.skeletonBox.alpha = 1f
        b.skeletonBox.visibility = View.GONE
    }

    protected fun showRows(rows: List<Row>) {
        val b = vb ?: return
        hasData = true
        stopSkeleton()
        adapter.submit(rows)
        if (rows.isEmpty()) {
            b.tvState.text = emptyText
            b.btnRetry.visibility = View.GONE
            b.stateBox.visibility = View.VISIBLE
        } else {
            b.stateBox.visibility = View.GONE
        }
    }

    protected fun showError(msg: String) {
        val b = vb ?: return
        stopSkeleton()
        if (hasData) {
            toast(msg)
            return
        }
        adapter.submit(emptyList())
        b.tvState.text = msg
        b.btnRetry.visibility = View.VISIBLE
        b.stateBox.visibility = View.VISIBLE
    }

    protected fun hijau() = androidx.core.content.ContextCompat.getColor(requireContext(), R.color.green)
    protected fun merah() = androidx.core.content.ContextCompat.getColor(requireContext(), R.color.red)
    protected fun kuning() = androidx.core.content.ContextCompat.getColor(requireContext(), R.color.amber)
}
