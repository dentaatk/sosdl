package online.gmblh.sosdl

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.ChipGroup
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.google.android.material.textfield.TextInputEditText
import com.yausername.aria2c.Aria2c
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class MainActivity : AppCompatActivity() {

    private val executor = Executors.newFixedThreadPool(3)
    private val mesinSiap = AtomicBoolean(false)
    private val jumlahDownload = java.util.concurrent.atomic.AtomicInteger(0)
    private val processIds = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    private lateinit var inputLink: TextInputEditText
    private lateinit var grupFormat: ChipGroup
    private lateinit var btnDownload: MaterialButton
    private lateinit var btnBatal: MaterialButton
    private lateinit var btnUpdate: MaterialButton
    private lateinit var btnIzin: MaterialButton
    private lateinit var progress: LinearProgressIndicator
    private lateinit var txtStatus: TextView
    private lateinit var txtVersi: TextView
    private lateinit var daftarHasil: LinearLayout

    private val folderHasil: File
        get() = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            "SOSDL"
        )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        inputLink = findViewById(R.id.inputLink)
        grupFormat = findViewById(R.id.grupFormat)
        btnDownload = findViewById(R.id.btnDownload)
        btnBatal = findViewById(R.id.btnBatal)
        btnUpdate = findViewById(R.id.btnUpdate)
        btnIzin = findViewById(R.id.btnIzin)
        progress = findViewById(R.id.progress)
        txtStatus = findViewById(R.id.txtStatus)
        txtVersi = findViewById(R.id.txtVersi)
        daftarHasil = findViewById(R.id.daftarHasil)

        btnDownload.isEnabled = false
        btnUpdate.isEnabled = false

        findViewById<MaterialButton>(R.id.btnTempel).setOnClickListener { tempelDariClipboard() }
        findViewById<MaterialButton>(R.id.btnBersihkan).setOnClickListener {
            inputLink.setText("")
        }
        btnDownload.setOnClickListener { mulaiDownload() }
        btnBatal.setOnClickListener { batalkanDownload() }
        btnUpdate.setOnClickListener { updateYtDlp() }
        btnIzin.setOnClickListener { mintaIzinPenyimpanan() }
        findViewById<MaterialButton>(R.id.btnFolder).setOnClickListener {
            startActivity(Intent(this, FolderActivity::class.java))
        }

        terimaLinkDariIntent(intent)
        perbaruiTombolIzin()
        mintaIzinPertamaKali()
        siapkanMesin()
        tampilkanHasil()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        terimaLinkDariIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        perbaruiTombolIzin()
        tampilkanHasil()
    }

    private fun terimaLinkDariIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val teks = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return
            val link = ekstrakLink(teks)
            if (link != null) {
                inputLink.setText(link)
                toast("Link diterima, tinggal pilih kualitas lalu Download")
            }
        }
    }

    private fun ekstrakLink(teks: String): String? {
        val cocok = Regex("""https?://[^\s]+""").find(teks) ?: return null
        return cocok.value.trimEnd('.', ',', ')', ']')
    }

    private fun tempelDariClipboard() {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip: ClipData? = clipboard.primaryClip
        val teks = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString()
        if (teks.isNullOrBlank()) {
            toast("Clipboard kosong")
            return
        }
        inputLink.setText(ekstrakLink(teks) ?: teks.trim())
    }

    /** Android 11+ : izin akses semua file. Android 10 ke bawah: izin tulis biasa. */
    private fun izinPenyimpananSiap(): Boolean {
        return if (Build.VERSION.SDK_INT >= 30) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(
                this, Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun perbaruiTombolIzin() {
        if (::btnIzin.isInitialized) {
            btnIzin.visibility = if (izinPenyimpananSiap()) View.GONE else View.VISIBLE
        }
    }

    /** Minta izin otomatis sekali saja saat pertama dibuka; sesudahnya lewat tombol. */
    private fun mintaIzinPertamaKali() {
        if (izinPenyimpananSiap()) return
        val prefs = getSharedPreferences("sosdl", Context.MODE_PRIVATE)
        if (prefs.getBoolean("sudahMintaIzin", false)) return
        prefs.edit().putBoolean("sudahMintaIzin", true).apply()
        mintaIzinPenyimpanan()
    }

    private fun mintaIzinPenyimpanan() {
        if (izinPenyimpananSiap()) {
            toast("Izin penyimpanan sudah aktif")
            perbaruiTombolIzin()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Izin penyimpanan")
            .setMessage(
                "SOSDL menyimpan hasil download ke folder Download/SOSDL supaya " +
                    "gampang ditemukan di file manager dan galeri. Untuk itu aplikasi " +
                    "butuh izin akses penyimpanan. Tanpa izin ini, download tidak " +
                    "bisa tersimpan."
            )
            .setPositiveButton("Izinkan") { _, _ -> bukaPermintaanIzin() }
            .setNegativeButton("Nanti saja") { _, _ ->
                txtStatus.text =
                    "Izin penyimpanan belum aktif. Ketuk tombol \"Izinkan akses " +
                        "penyimpanan\" kapan pun kamu siap."
            }
            .show()
    }

    private fun bukaPermintaanIzin() {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                )
            } catch (_: Exception) {
                try {
                    startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                } catch (_: Exception) {
                    toast("Buka Pengaturan > Aplikasi > SOSDL > Izin, lalu aktifkan akses penyimpanan")
                }
            }
        } else {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(
                    Manifest.permission.WRITE_EXTERNAL_STORAGE,
                    Manifest.permission.READ_EXTERNAL_STORAGE
                ),
                1001
            )
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 1001) {
            perbaruiTombolIzin()
            txtStatus.text = if (izinPenyimpananSiap()) {
                "Izin penyimpanan aktif. Siap download."
            } else {
                "Izin penyimpanan ditolak, hasil download tidak bisa tersimpan. " +
                    "Ketuk tombol \"Izinkan akses penyimpanan\" untuk mencoba lagi."
            }
        }
    }

    private fun siapkanMesin() {
        executor.execute {
            try {
                YoutubeDL.init(applicationContext)
                FFmpeg.init(applicationContext)
                try {
                    Aria2c.init(applicationContext)
                } catch (_: Exception) {
                    // aria2c opsional; download tetap jalan tanpa dia
                }
                mesinSiap.set(true)
                runOnUiThread {
                    btnDownload.isEnabled = true
                    btnUpdate.isEnabled = true
                    txtStatus.text = "Siap. Tempel link, pilih kualitas, lalu Download."
                    tampilkanVersi()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    txtStatus.text = "Mesin yt-dlp gagal disiapkan: ${e.message}"
                }
            }
        }
    }

    private fun tampilkanVersi() {
        val versi = try {
            YoutubeDL.version(applicationContext)
        } catch (_: Exception) {
            null
        }
        txtVersi.text = if (versi.isNullOrBlank()) {
            "yt-dlp bawaan aplikasi"
        } else {
            "Versi yt-dlp: $versi"
        }
    }

    private fun mulaiDownload() {
        if (!mesinSiap.get()) {
            toast("Mesin yt-dlp masih disiapkan, tunggu sebentar")
            return
        }
        if (jumlahDownload.get() >= 2) {
            toast("Sudah 2 download jalan, tunggu satu selesai ya")
            return
        }
        val link = ekstrakLink(inputLink.text?.toString() ?: "")
        if (link == null) {
            toast("Link-nya belum valid, tempel link video dulu ya")
            return
        }

        if (!izinPenyimpananSiap()) {
            txtStatus.text =
                "Izin penyimpanan belum aktif, download belum bisa disimpan ke Download/SOSDL."
            mintaIzinPenyimpanan()
            return
        }

        val folder = folderHasil
        if (!folder.exists()) folder.mkdirs()
        if (!folder.isDirectory || !folder.canWrite()) {
            txtStatus.text =
                "Folder Download/SOSDL tidak bisa ditulis. Cek izin penyimpanan, lalu coba lagi."
            perbaruiTombolIzin()
            return
        }

        val request = YoutubeDLRequest(link)
        request.addOption("--no-mtime")
        request.addOption("--windows-filenames")
        request.addOption("--no-playlist")
        request.addOption("--concurrent-fragments", "4")
        request.addOption("--buffer-size", "1M")
        request.addOption("--retries", "3")
        request.addOption("--fragment-retries", "3")
        request.addOption("-o", File(folder, "%(title).150s.%(ext)s").absolutePath)

        when (grupFormat.checkedChipId) {
            R.id.chip1080 -> {
                request.addOption("-f", "bv*[height<=1080]+ba/b[height<=1080]/b")
                request.addOption("--merge-output-format", "mp4")
            }
            R.id.chip720 -> {
                request.addOption("-f", "bv*[height<=720]+ba/b[height<=720]/b")
                request.addOption("--merge-output-format", "mp4")
            }
            R.id.chip480 -> {
                request.addOption("-f", "bv*[height<=480]+ba/b[height<=480]/b")
                request.addOption("--merge-output-format", "mp4")
            }
            R.id.chipMp3 -> {
                // Audio saja, jangan pernah ambil video. 128K = kecil.
                request.addOption("-f", "ba[ext=m4a]/ba/bestaudio")
                request.addOption("-x")
                request.addOption("--audio-format", "mp3")
                request.addOption("--audio-quality", "128K")
            }
            R.id.chipM4a -> {
                request.addOption("-f", "ba[ext=m4a]/ba/bestaudio")
                request.addOption("-x")
                request.addOption("--audio-format", "m4a")
            }
            else -> {
                request.addOption("-f", "bv*+ba/b")
                request.addOption("--merge-output-format", "mp4")
            }
        }

        val labelFormat = when (grupFormat.checkedChipId) {
            R.id.chip1080 -> "Video 1080p"
            R.id.chip720 -> "Video 720p"
            R.id.chip480 -> "Video 480p"
            R.id.chipMp3 -> "Audio MP3"
            R.id.chipM4a -> "Audio M4A"
            else -> "Video terbaik"
        }
        val sebelum = folder.listFiles()
            ?.filter { it.isFile }
            ?.associate { it.absolutePath to it.lastModified() }
            .orEmpty()

        val id = "sosdl-" + System.currentTimeMillis() + "-" + (0..9999).random()
        processIds += id
        jumlahDownload.incrementAndGet()
        DownloadState.mulai(id, link, labelFormat)
        setUiDownload(true)
        txtStatus.text = "Menghubungi situs dan menyiapkan download…"

        executor.execute {
            try {
                YoutubeDL.execute(request, id) { persen, etaDetik, baris ->
                    runOnUiThread {
                        if (persen >= 0f) {
                            progress.isIndeterminate = false
                            progress.progress = persen.toInt().coerceIn(0, 100)
                        }
                        DownloadState.perbarui(id, persen, formatProgres(persen, etaDetik, baris))
                        txtStatus.text = formatProgres(persen, etaDetik, baris) +
                            if (jumlahDownload.get() > 1) " · ${jumlahDownload.get()} download jalan" else ""
                    }
                }
                // Catat file baru/berubah ke riwayat persisten.
                val sesudah = folder.listFiles()
                    ?.filter { it.isFile && !it.name.endsWith(".part") }
                    .orEmpty()
                val baru = sesudah.filter {
                    sebelum[it.absolutePath]?.let { lama -> it.lastModified() > lama } ?: true
                }
                (baru.ifEmpty {
                    listOfNotNull(sesudah.maxByOrNull { it.lastModified() })
                }).forEach { RiwayatStore.tambah(this, it, link) }
                runOnUiThread {
                    txtStatus.text = "Selesai. File ada di folder Download/SOSDL."
                    toast("Download selesai")
                    pindaiGaleri()
                    tampilkanHasil()
                }
            } catch (e: YoutubeDL.CanceledException) {
                runOnUiThread { txtStatus.text = "Download dibatalkan." }
            } catch (e: Exception) {
                runOnUiThread {
                    txtStatus.text =
                        "Gagal: ${pesanGalatSingkat(e)}\nCoba tombol Update yt-dlp, lalu ulangi. " +
                            "Video yang butuh login/cookies memang tidak bisa diunduh aplikasi ini."
                }
            } finally {
                DownloadState.selesai(id)
                processIds -= id
                val sisa = jumlahDownload.decrementAndGet()
                runOnUiThread { setUiDownload(sisa > 0) }
            }
        }
    }

    private fun formatProgres(persen: Float, etaDetik: Long, baris: String): String {
        val kecepatan = Regex("""at\s+([0-9.]+\s*[KMG]iB/s)""").find(baris)?.groupValues?.get(1)
        val bagian = mutableListOf<String>()
        if (persen >= 0f) bagian += "%.1f%%".format(persen)
        if (!kecepatan.isNullOrBlank()) bagian += kecepatan
        if (etaDetik > 0) bagian += "sisa ±${formatDurasi(etaDetik)}"
        return if (bagian.isEmpty()) "Mengunduh…" else "Mengunduh… " + bagian.joinToString(" · ")
    }

    private fun formatDurasi(detik: Long): String {
        val m = detik / 60
        val s = detik % 60
        return if (m > 0) "${m}m ${s}d" else "${s}d"
    }

    private fun pesanGalatSingkat(e: Exception): String {
        val pesan = e.message ?: e.javaClass.simpleName
        val barisError = pesan.lineSequence()
            .firstOrNull { it.contains("ERROR", ignoreCase = true) }
        return (barisError ?: pesan).take(300)
    }

    private fun batalkanDownload() {
        if (processIds.isEmpty()) return
        txtStatus.text = "Membatalkan…"
        val ids = synchronized(processIds) { processIds.toList() }
        Thread { ids.forEach { YoutubeDL.destroyProcessById(it) } }.start()
    }

    private fun setUiDownload(jalan: Boolean) {
        // Tombol tetap aktif: boleh antre sampai 2 download bersamaan.
        btnDownload.isEnabled = mesinSiap.get()
        btnUpdate.isEnabled = !jalan && mesinSiap.get()
        btnBatal.visibility = if (jalan) View.VISIBLE else View.GONE
        progress.visibility = if (jalan) View.VISIBLE else View.GONE
        if (jalan) {
            progress.isIndeterminate = true
            progress.progress = 0
        }
    }

    private fun updateYtDlp() {
        if (jumlahDownload.get() > 0) {
            toast("Tunggu download selesai dulu ya")
            return
        }
        btnUpdate.isEnabled = false
        txtStatus.text = "Memeriksa update yt-dlp…"
        executor.execute {
            try {
                val status = YoutubeDL.updateYoutubeDL(
                    applicationContext,
                    YoutubeDL.UpdateChannel.STABLE
                )
                runOnUiThread {
                    txtStatus.text = when (status) {
                        YoutubeDL.UpdateStatus.DONE -> "yt-dlp berhasil diperbarui ke versi terbaru."
                        YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE -> "yt-dlp sudah versi terbaru."
                        else -> "Update selesai."
                    }
                    tampilkanVersi()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    txtStatus.text = "Update gagal: ${pesanGalatSingkat(e)}"
                }
            } finally {
                runOnUiThread { btnUpdate.isEnabled = mesinSiap.get() }
            }
        }
    }

    private fun pindaiGaleri() {
        val berkas = folderHasil.listFiles()?.map { it.absolutePath }?.toTypedArray() ?: return
        if (berkas.isNotEmpty()) {
            MediaScannerConnection.scanFile(this, berkas, null, null)
        }
    }

    private fun tampilkanHasil() {
        if (!::daftarHasil.isInitialized) return
        daftarHasil.removeAllViews()
        val berkas = folderHasil.listFiles()
            ?.filter { it.isFile && !it.name.endsWith(".part") }
            ?.sortedByDescending { it.lastModified() }
            ?.take(30)
            .orEmpty()

        if (berkas.isEmpty()) {
            daftarHasil.addView(TextView(this).apply {
                text = "Belum ada hasil download."
                setTextColor(ContextCompat.getColor(this@MainActivity, R.color.muted))
                textSize = 13f
            })
            return
        }

        for (file in berkas) {
            val baris = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, 10, 0, 10)
                isClickable = true
                isFocusable = true
                setOnClickListener { bukaFile(file) }
            }
            baris.addView(TextView(this).apply {
                text = file.name
                setTextColor(ContextCompat.getColor(this@MainActivity, R.color.text))
                textSize = 14f
                maxLines = 2
            })
            baris.addView(TextView(this).apply {
                text = formatUkuran(file.length())
                setTextColor(ContextCompat.getColor(this@MainActivity, R.color.muted))
                textSize = 12f
            })
            daftarHasil.addView(baris)
        }
    }

    private fun formatUkuran(bytes: Long): String {
        val mb = bytes / 1024.0 / 1024.0
        return if (mb >= 1) "%.1f MB".format(mb) else "%.0f KB".format(bytes / 1024.0)
    }

    private fun bukaFile(file: File) {
        try {
            val uri: Uri = FileProvider.getUriForFile(
                this,
                "online.gmblh.sosdl.fileprovider",
                file
            )
            val tipe = when (file.extension.lowercase()) {
                "mp3", "m4a", "aac", "ogg", "opus", "wav" -> "audio/*"
                else -> "video/*"
            }
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, tipe)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(intent)
        } catch (e: Exception) {
            toast("Tidak ada aplikasi untuk membuka file ini")
        }
    }

    private fun toast(pesan: String) {
        Toast.makeText(this, pesan, Toast.LENGTH_SHORT).show()
    }
}
