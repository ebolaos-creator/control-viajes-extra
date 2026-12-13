package com.transvima.controlviajesextra

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {

    private lateinit var web: WebView
    private lateinit var db: Db
    private var fileCallback: ValueCallback<Array<Uri>>? = null
    private val reqFile = 1
    private val reqBackup = 2
    private val defaultName = "Edilberto Bolaños Masis"

    private val logoFile: File get() = File(filesDir, "logo.txt")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        db = Db(this)
        web = WebView(this)
        setContentView(web)
        val s = web.settings
        s.javaScriptEnabled = true
        s.domStorageEnabled = true
        s.allowFileAccess = true
        s.setSupportZoom(false)
        web.setBackgroundColor(0xFFEEF1F6.toInt())
        web.addJavascriptInterface(Bridge(), "Android")
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val u = request?.url ?: return false
                if (u.scheme == "http" || u.scheme == "https") {
                    try {
                        startActivity(Intent(Intent.ACTION_VIEW, u))
                    } catch (e: Exception) {
                        toast("No se pudo abrir el enlace")
                    }
                    return true
                }
                return false
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                fileCallback?.onReceiveValue(null)
                fileCallback = filePathCallback
                return try {
                    startActivityForResult(fileChooserParams!!.createIntent(), reqFile)
                    true
                } catch (e: Exception) {
                    fileCallback = null
                    false
                }
            }
        }
        web.loadUrl("file:///android_asset/index.html")
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == reqFile) {
            fileCallback?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(resultCode, data))
            fileCallback = null
        } else if (requestCode == reqBackup && resultCode == RESULT_OK && data?.data != null) {
            val uri = data.data!!
            Thread {
                try {
                    val t = contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() }
                    web.post { web.evaluateJavascript("window.onBackupText(" + JSONObject.quote(t) + ")", null) }
                } catch (e: Exception) {
                    toast("No se pudo leer el archivo")
                }
            }.start()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        web.evaluateJavascript("(function(){if(U.v!=='home'){go('home');return 1}return 0})()") { r ->
            if (r != "1") super@MainActivity.onBackPressed()
        }
    }

    private fun toast(m: String) {
        runOnUiThread { Toast.makeText(this, m, Toast.LENGTH_LONG).show() }
    }

    private fun logoText(): String? = if (logoFile.exists()) logoFile.readText() else null

    private fun decodeLogo(d: String?): Bitmap? {
        if (d.isNullOrEmpty()) return null
        return try {
            val b = Base64.decode(d.substringAfter("base64,"), Base64.DEFAULT)
            BitmapFactory.decodeByteArray(b, 0, b.size)
        } catch (e: Exception) {
            null
        }
    }

    private fun saveDownload(name: String, mime: String, bytes: ByteArray): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= 29) {
                val v = ContentValues()
                v.put(MediaStore.Downloads.DISPLAY_NAME, name)
                v.put(MediaStore.Downloads.MIME_TYPE, mime)
                v.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Control Viajes Extra")
                val u = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v) ?: return false
                contentResolver.openOutputStream(u)?.use { it.write(bytes) }
                true
            } else {
                val d = File(getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS), "Control Viajes Extra")
                d.mkdirs()
                File(d, name).writeBytes(bytes)
                true
            }
        } catch (e: Exception) {
            false
        }
    }

    private fun shareFile(name: String, mime: String, bytes: ByteArray, title: String) {
        val dir = File(cacheDir, "shared")
        dir.mkdirs()
        val f = File(dir, name)
        f.writeBytes(bytes)
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", f)
        val i = Intent(Intent.ACTION_SEND)
        i.type = mime
        i.putExtra(Intent.EXTRA_STREAM, uri)
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        startActivity(Intent.createChooser(i, title))
    }

    private fun JSONObject.s(k: String): String = if (isNull(k)) "" else getString(k)

    inner class Bridge {

        @JavascriptInterface
        fun load(): String {
            val o = JSONObject()
            o.put("driver", db.driver() ?: defaultName)
            val arr = JSONArray()
            for (t in db.trips()) {
                val j = JSONObject()
                j.put("id", t.id)
                j.put("fecha", t.fecha)
                j.put("ruta", t.ruta)
                j.put("placa", t.placa)
                j.put("monto", t.monto)
                j.put("otorgado", t.otorgado)
                j.put("obs", t.obs)
                j.put("pagado", t.pagado)
                j.put("fechaPago", t.fechaPago ?: JSONObject.NULL)
                j.put("hora", t.hora)
                j.put("rech", t.rech)
                arr.put(j)
            }
            val reg = JSONArray()
            for (r in db.jornadas()) reg.put(JSONObject().put("id", r.id).put("fecha", r.fecha).put("ruta", r.ruta).put("hora", r.hora))
            o.put("reg", reg)
            o.put("trips", arr)
            o.put("logo", logoText() ?: JSONObject.NULL)
            return o.toString()
        }

        @JavascriptInterface
        fun save(json: String) {
            try {
                val o = JSONObject(json)
                val arr = o.getJSONArray("trips")
                val list = ArrayList<Trip>()
                for (i in 0 until arr.length()) {
                    val t = arr.getJSONObject(i)
                    list.add(
                        Trip(
                            t.getLong("id"), t.getString("fecha"), t.getString("ruta"), t.getString("placa"),
                            t.getDouble("monto"), t.s("otorgado"), t.s("obs"), t.optBoolean("pagado", false),
                            if (t.isNull("fechaPago")) null else t.getString("fechaPago"),
                            t.s("hora"), t.optBoolean("rech", false)
                        )
                    )
                }
                val reg = ArrayList<Jornada>()
                val ra = o.optJSONArray("reg") ?: JSONArray()
                for (i in 0 until ra.length()) {
                    val r = ra.getJSONObject(i)
                    reg.add(Jornada(r.getLong("id"), r.getString("fecha"), r.getString("ruta"), r.s("hora")))
                }
                db.replaceAll(o.s("driver").ifBlank { defaultName }, list, reg)
                if (o.isNull("logo")) logoFile.delete() else logoFile.writeText(o.getString("logo"))
            } catch (e: Exception) {
                toast("No se pudo guardar la información")
            }
        }

        @JavascriptInterface
        fun copy(t: String) {
            runOnUiThread {
                val cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("Informe", t))
            }
        }

        @JavascriptInterface
        fun sharePdf(d1: String, d2: String) = pdf(d1, d2, false)

        @JavascriptInterface
        fun sharePdfReg(d1: String, d2: String) = pdf(d1, d2, true)

        private fun pdf(d1: String, d2: String, jornada: Boolean) {
            try {
                val rep = PdfReport(db.driver() ?: defaultName, decodeLogo(logoText()), d1, d2, db.trips())
                val bytes = if (jornada) rep.buildReg(db.jornadas()) else rep.build()
                val name = "Informe_${if (jornada) "jornada" else "viajes"}_${d1}_a_${d2}.pdf"
                val ok = saveDownload(name, "application/pdf", bytes)
                toast(if (ok) "Informe guardado en Descargas/Control Viajes Extra" else "No se pudo guardar el archivo")
                runOnUiThread { shareFile(name, "application/pdf", bytes, "Compartir informe") }
            } catch (e: Exception) {
                toast("No se pudo generar el informe")
            }
        }

        @JavascriptInterface
        fun shareBackup(json: String) {
            try {
                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                val name = "Copia_ControlViajesExtra_$stamp.json"
                val bytes = json.toByteArray(Charsets.UTF_8)
                val ok = saveDownload(name, "application/json", bytes)
                toast(if (ok) "Copia guardada en Descargas/Control Viajes Extra" else "No se pudo guardar la copia")
                runOnUiThread { shareFile(name, "application/json", bytes, "Compartir copia de seguridad") }
            } catch (e: Exception) {
                toast("No se pudo crear la copia")
            }
        }

        @JavascriptInterface
        fun pickBackup() {
            runOnUiThread {
                val i = Intent(Intent.ACTION_GET_CONTENT)
                i.type = "*/*"
                i.addCategory(Intent.CATEGORY_OPENABLE)
                startActivityForResult(i, reqBackup)
            }
        }
    }
}
