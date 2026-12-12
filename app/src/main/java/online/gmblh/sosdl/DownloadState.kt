package online.gmblh.sosdl

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Keadaan download yang sedang jalan, dibaca layar Folder. */
object DownloadState {

    data class Aktif(
        val id: String,
        val link: String,
        val format: String,
        val mulai: Long,
        @Volatile var persen: Float = -1f,
        @Volatile var status: String = "Menyiapkan…"
    )

    private val aktifMap = LinkedHashMap<String, Aktif>()

    @Synchronized
    fun mulai(id: String, link: String, format: String) {
        aktifMap[id] = Aktif(id, link, format, System.currentTimeMillis())
    }

    @Synchronized
    fun perbarui(id: String, persen: Float, status: String) {
        aktifMap[id]?.let {
            it.persen = persen
            it.status = status
        }
    }

    @Synchronized
    fun selesai(id: String) {
        aktifMap.remove(id)
    }

    @Synchronized
    fun daftarAktif(): List<Aktif> = aktifMap.values.toList()
}

/** Riwayat unduhan persisten sederhana (SharedPreferences + JSON). */
object RiwayatStore {

    data class Entri(
        val nama: String,
        val path: String,
        val ukuran: Long,
        val tanggal: Long,
        val link: String
    )

    private const val PREFS = "sosdl_riwayat"
    private const val KUNCI = "entri"
    private const val MAKS = 100

    fun tambah(context: Context, file: File, link: String) {
        val daftar = muat(context).toMutableList()
        daftar.removeAll { it.path == file.absolutePath }
        daftar.add(
            0,
            Entri(file.name, file.absolutePath, file.length(), System.currentTimeMillis(), link)
        )
        simpan(context, daftar.take(MAKS))
    }

    fun muat(context: Context): List<Entri> {
        val mentah = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KUNCI, null) ?: return emptyList()
        return try {
            val arr = JSONArray(mentah)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                Entri(
                    o.optString("nama"),
                    o.optString("path"),
                    o.optLong("ukuran"),
                    o.optLong("tanggal"),
                    o.optString("link")
                )
            }.filter { it.path.isNotBlank() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun hapus(context: Context, path: String) {
        simpan(context, muat(context).filter { it.path != path })
    }

    private fun simpan(context: Context, daftar: List<Entri>) {
        val arr = JSONArray()
        daftar.forEach {
            arr.put(
                JSONObject()
                    .put("nama", it.nama)
                    .put("path", it.path)
                    .put("ukuran", it.ukuran)
                    .put("tanggal", it.tanggal)
                    .put("link", it.link)
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KUNCI, arr.toString()).apply()
    }
}
