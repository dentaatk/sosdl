package online.gmblh.sosdl

import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.google.android.material.button.MaterialButton
import com.google.android.material.progressindicator.LinearProgressIndicator
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Layar Folder: yang sedang diunduh + riwayat unduhan. */
class FolderActivity : AppCompatActivity() {

    private lateinit var wadahAktif: LinearLayout
    private lateinit var wadahRiwayat: LinearLayout
    private val handler = Handler(Looper.getMainLooper())
    private val penyegar = object : Runnable {
        override fun run() {
            tampilkanAktif()
            handler.postDelayed(this, 1000)
        }
    }

    private val folderHasil: File
        get() = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            "SOSDL"
        )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_folder)
        wadahAktif = findViewById(R.id.daftarAktif)
        wadahRiwayat = findViewById(R.id.daftarRiwayat)
        findViewById<MaterialButton>(R.id.btnBukaFolder).setOnClickListener { bukaFolder() }
        tampilkanRiwayat()
    }

    override fun onResume() {
        super.onResume()
        handler.post(penyegar)
        tampilkanRiwayat()
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(penyegar)
    }

    private fun tampilkanAktif() {
        if (!::wadahAktif.isInitialized) return
        wadahAktif.removeAllViews()
        val aktif = DownloadState.daftarAktif()
        if (aktif.isEmpty()) {
            wadahAktif.addView(teksKecil("Tidak ada unduhan yang sedang berjalan."))
            return
        }
        for (item in aktif) {
            val baris = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, 10, 0, 10)
            }
            baris.addView(TextView(this).apply {
                text = "${item.format} · ${item.link}"
                setTextColor(ContextCompat.getColor(this@FolderActivity, R.color.text))
                textSize = 14f
                maxLines = 2
            })
            baris.addView(LinearProgressIndicator(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = 8 }
                if (item.persen >= 0f) {
                    isIndeterminate = false
                    progress = item.persen.toInt().coerceIn(0, 100)
                } else {
                    isIndeterminate = true
                }
            })
            baris.addView(teksKecil(item.status))
            wadahAktif.addView(baris)
        }
    }

    private fun tampilkanRiwayat() {
        if (!::wadahRiwayat.isInitialized) return
        wadahRiwayat.removeAllViews()
        val riwayat = RiwayatStore.muat(this)
        if (riwayat.isEmpty()) {
            wadahRiwayat.addView(teksKecil("Belum ada riwayat unduhan."))
            return
        }
        val formatTanggal = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale("id", "ID"))
        for (entri in riwayat) {
            val file = File(entri.path)
            val ada = file.exists()
            val baris = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, 10, 0, 10)
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    if (ada) bukaFile(file)
                    else toast("File sudah tidak ada di folder")
                }
                setOnLongClickListener {
                    dialogHapus(entri, file)
                    true
                }
            }
            baris.addView(TextView(this).apply {
                text = entri.nama
                setTextColor(ContextCompat.getColor(this@FolderActivity, R.color.text))
                textSize = 14f
                maxLines = 2
            })
            baris.addView(teksKecil(
                "${formatUkuran(if (ada) file.length() else entri.ukuran)} · " +
                    formatTanggal.format(Date(entri.tanggal)) +
                    if (ada) "" else " · file sudah hilang"
            ))
            wadahRiwayat.addView(baris)
        }
    }

    private fun dialogHapus(entri: RiwayatStore.Entri, file: File) {
        AlertDialog.Builder(this)
            .setTitle(entri.nama)
            .setMessage("Pilih yang mau dihapus. Menghapus dari riwayat tidak menghapus file-nya.")
            .setPositiveButton("Hapus dari riwayat") { _, _ ->
                RiwayatStore.hapus(this, entri.path)
                tampilkanRiwayat()
            }
            .setNegativeButton("Hapus file juga") { _, _ ->
                if (file.exists()) file.delete()
                MediaScannerConnection.scanFile(this, arrayOf(entri.path), null, null)
                RiwayatStore.hapus(this, entri.path)
                tampilkanRiwayat()
                toast("File dihapus")
            }
            .setNeutralButton("Batal", null)
            .show()
    }

    private fun bukaFolder() {
        val folder = folderHasil
        if (!folder.exists()) folder.mkdirs()
        try {
            val uri: Uri = FileProvider.getUriForFile(
                this, "online.gmblh.sosdl.fileprovider", folder
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "vnd.android.document/directory")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(intent)
        } catch (_: Exception) {
            toast("Buka file manager, masuk ke folder Download/SOSDL")
        }
    }

    private fun bukaFile(file: File) {
        try {
            val uri: Uri = FileProvider.getUriForFile(
                this, "online.gmblh.sosdl.fileprovider", file
            )
            val tipe = when (file.extension.lowercase()) {
                "mp3", "m4a", "aac", "ogg", "opus", "wav" -> "audio/*"
                else -> "video/*"
            }
            startActivity(Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, tipe)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            })
        } catch (_: Exception) {
            toast("Tidak ada aplikasi untuk membuka file ini")
        }
    }

    private fun teksKecil(teks: String): TextView = TextView(this).apply {
        text = teks
        setTextColor(ContextCompat.getColor(this@FolderActivity, R.color.muted))
        textSize = 12f
    }

    private fun formatUkuran(bytes: Long): String {
        val mb = bytes / 1024.0 / 1024.0
        return if (mb >= 1) "%.1f MB".format(mb) else "%.0f KB".format(bytes / 1024.0)
    }

    private fun toast(pesan: String) {
        Toast.makeText(this, pesan, Toast.LENGTH_SHORT).show()
    }
}
