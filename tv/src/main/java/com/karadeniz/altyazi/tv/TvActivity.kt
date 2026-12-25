package com.karadeniz.altyazi.tv

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.net.Inet4Address
import java.net.NetworkInterface

/**
 * Kurulum ekranı: solda TV adresi ve durum, sağda kumandayla gezilen seçenekler.
 * Altyazı ayarı yoktur; telefondan gelir.
 */
class TvActivity : Activity() {

    private lateinit var adresYazi: TextView
    private lateinit var sonGelen: TextView
    private lateinit var testYazi: TextView
    private lateinit var sunucu: Pair<View, TextView>
    private lateinit var izinDurumu: Pair<View, TextView>
    private lateinit var testResim: ImageView
    private lateinit var guncelSatir: LinearLayout
    private lateinit var guncelleyici: Guncelleyici
    private var gosterilenResim: Any? = null
    private var gece = true

    private val zemin get() = if (gece) Color.rgb(16, 14, 34) else Color.rgb(236, 236, 246)
    private val kart get() = if (gece) Color.rgb(40, 37, 72) else Color.WHITE
    private val on get() = if (gece) Color.WHITE else Color.rgb(16, 14, 34)
    private val soluk get() = if (gece) Color.rgb(178, 174, 214) else Color.rgb(88, 84, 122)

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != 7) return
        if (resultCode == RESULT_OK && data != null) {
            val i = Intent(this, AltyaziServisi::class.java)
                .setAction(AltyaziServisi.EYLEM_TEST)
                .putExtra(AltyaziServisi.EK_KOD, resultCode)
                .putExtra(AltyaziServisi.EK_VERI, data)
            if (android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
        } else AltyaziServisi.testSonucu = "Ekran yakalama izni verilmedi."
    }
    private val ana = Handler(Looper.getMainLooper())
    private val yenile = object : Runnable {
        override fun run() { durumuYaz(); ana.postDelayed(this, 1500) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val p = getSharedPreferences("tv", Context.MODE_PRIVATE)
        gece = p.getBoolean("gece", true)
        setTheme(
            if (gece) android.R.style.Theme_DeviceDefault_NoActionBar
            else android.R.style.Theme_DeviceDefault_Light_NoActionBar
        )
        super.onCreate(savedInstanceState)
        AltyaziServisi.baslat(this)
        guncelleyici = Guncelleyici(this) { asama, mesaj, _ -> guncelYaz(asama, mesaj) }

        // Sol: telefona yazılacak adres ve durum
        val sol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(yazi("Altyazı TV", 28f, on, true))
                addView(yazi("v${BuildConfig.VERSION_NAME}", 15f, soluk).apply { setPadding(dp(10), dp(6), 0, 0) },
                    LinearLayout.LayoutParams(0, -2, 1f))
                addView(yuvarlakDugme(if (gece) R.drawable.ios_gunes else R.drawable.ios_ay,
                    if (gece) "Gündüz moduna geç" else "Gece moduna geç") {
                    p.edit().putBoolean("gece", !gece).apply()
                    recreate()
                })
                addView(yuvarlakDugme(R.drawable.ios_paylas, "Uygulamayı paylaş") { paylas() })
            })
            addView(yazi("Bu TV'nin adresi", 16f, soluk).apply { setPadding(0, dp(30), 0, 0) })
        }
        adresYazi = yazi("", 38f, on, true)
        sol.addView(adresYazi)
        sol.addView(yazi("Telefondaki Altyazı uygulaması TV'yi kendi bulur. Bulamazsa bu adresi yaz.", 15f, soluk)
            .apply { setPadding(0, dp(4), dp(24), dp(20)) })
        sunucu = durumSatiri(sol)
        izinDurumu = durumSatiri(sol)
        sonGelen = yazi("", 15f, soluk).apply { setPadding(0, dp(12), dp(24), 0); maxLines = 2 }
        sol.addView(sonGelen)
        testYazi = yazi("", 15f, soluk).apply { setPadding(0, dp(4), dp(24), 0); maxLines = 3 }
        sol.addView(testYazi)
        testResim = ImageView(this).apply { adjustViewBounds = true; maxHeight = dp(120) }
        sol.addView(testResim, LinearLayout.LayoutParams(dp(210), -2).apply { topMargin = dp(8) })
        sol.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
        sol.addView(yazi("© Mehmet Karadeniz, 2026-2027", 13f, soluk))

        // Sağ: kumandayla gezilen liste
        val liste = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            // Odakta büyüyen satır kırpılmasın
            setPadding(dp(14), dp(8), dp(14), dp(8))
            clipToPadding = false
            clipChildren = false
        }
        guncelSatir = satir(R.drawable.ios_indir, "Güncelleme", "Yeni sürüm var mı diye bak") { guncelleyici.dokun() }
        val izin = satir(R.drawable.ios_katman, "Üstte gösterme izni", "Altyazının oyunun üstünde görünmesi için gerekli") {
            try {
                startActivity(
                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
                )
            } catch (_: Exception) {
                testYazi.text = "Bu TV'de izin ekranı yok. Bilgisayardan bir kez şunu çalıştır:\n" +
                    "adb shell appops set $packageName SYSTEM_ALERT_WINDOW allow"
            }
        }
        liste.addView(izin)
        liste.addView(satir(R.drawable.ios_video, "Ekran okuma testi", "İzin ver, 15 saniye içinde Xbox'a geç") {
            if (!Settings.canDrawOverlays(this)) {
                AltyaziServisi.testSonucu = "önce üstte gösterme iznini ver"
                return@satir
            }
            try {
                val mpm = getSystemService(MediaProjectionManager::class.java)
                @Suppress("DEPRECATION")
                startActivityForResult(mpm.createScreenCaptureIntent(), 7)
            } catch (_: Exception) {
                AltyaziServisi.testSonucu = "bu TV'de ekran yakalama izni ekranı yok"
            }
        })
        liste.addView(guncelSatir)
        liste.addView(yazi("Bu ekranı kapatabilirsin. Uygulama arka planda çalışır ve TV açılınca kendiliğinden başlar.", 14f, soluk)
            .apply { setPadding(dp(8), dp(12), dp(8), 0) })

        setContentView(LinearLayout(this).apply {
            setBackgroundColor(zemin)
            setPadding(dp(48), dp(32), dp(34), dp(24))
            clipToPadding = false
            clipChildren = false
            addView(sol, LinearLayout.LayoutParams(0, -1, 1f))
            addView(ScrollView(context).apply {
                isVerticalScrollBarEnabled = false
                isFocusable = false
                addView(liste)
            }, LinearLayout.LayoutParams(0, -1, 1.05f))
        })
        izin.requestFocus()
    }

    override fun onResume() { super.onResume(); ana.post(yenile); guncelleyici.bak() }
    override fun onPause() { super.onPause(); ana.removeCallbacks(yenile) }
    override fun onDestroy() { guncelleyici.kapat(); super.onDestroy() }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun yazi(s: String, sp: Float, renk: Int, kalin: Boolean = false) = TextView(this).apply {
        text = s
        textSize = sp
        setTextColor(renk)
        typeface = Typeface.create(if (kalin) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)
    }

    private fun sekil(renk: Int, yaricap: Int) = GradientDrawable().apply { setColor(renk); cornerRadius = dp(yaricap).toFloat() }

    private fun durumSatiri(kok: LinearLayout): Pair<View, TextView> {
        val nokta = View(this)
        val metin = yazi("", 17f, on)
        kok.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(5), 0, dp(5))
            addView(nokta, LinearLayout.LayoutParams(dp(11), dp(11)).apply { marginEnd = dp(12) })
            addView(metin)
        })
        return nokta to metin
    }

    private fun yaz(s: Pair<View, TextView>, iyi: Boolean, metin: String) {
        s.first.background = sekil(if (iyi) Color.rgb(48, 209, 88) else Color.rgb(255, 69, 58), 6)
        s.second.text = metin
    }

    private fun yuvarlakDugme(ikon: Int, aciklama: String, tik: () -> Unit) = ImageView(this).apply {
        setImageResource(ikon)
        contentDescription = aciklama
        setPadding(dp(12), dp(12), dp(12), dp(12))
        isFocusable = true
        isClickable = true
        val mor = if (gece) Color.rgb(169, 166, 255) else Color.rgb(84, 81, 201)
        fun boya(odak: Boolean) {
            background = sekil(if (odak) mor else kart, 24)
            imageTintList = ColorStateList.valueOf(if (!odak) mor else if (gece) Color.rgb(16, 14, 34) else Color.WHITE)
        }
        boya(false)
        setOnFocusChangeListener { _, o -> boya(o) }
        setOnClickListener { tik() }
        layoutParams = LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginEnd = dp(12) }
    }

    /** tvOS satırı: odaklanınca beyazlaşır ve öne çıkar. */
    private fun satir(ikon: Int, ad: String, aciklama: String, tik: () -> Unit): LinearLayout {
        val resim = ImageView(this).apply { setImageResource(ikon) }
        val baslik = yazi(ad, 19f, on, true)
        val alt = yazi(aciklama, 14f, soluk)
        return LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(72)
            setPadding(dp(20), dp(10), dp(20), dp(10))
            isFocusable = true
            isClickable = true
            tag = alt
            addView(resim, LinearLayout.LayoutParams(dp(28), dp(28)).apply { marginEnd = dp(18) })
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(baslik)
                addView(alt)
            }, LinearLayout.LayoutParams(0, -2, 1f))
            fun boya(odak: Boolean) {
                val koyu = Color.rgb(16, 14, 34)
                background = sekil(if (!odak) kart else if (gece) Color.WHITE else Color.rgb(84, 81, 201), 18)
                resim.imageTintList = ColorStateList.valueOf(if (!odak) (if (gece) Color.rgb(169, 166, 255) else Color.rgb(84, 81, 201)) else if (gece) Color.rgb(84, 81, 201) else Color.WHITE)
                baslik.setTextColor(if (!odak) on else if (gece) koyu else Color.WHITE)
                alt.setTextColor(if (!odak) soluk else if (gece) Color.rgb(88, 84, 122) else Color.rgb(226, 225, 255))
                animate().scaleX(if (odak) 1.03f else 1f).scaleY(if (odak) 1.03f else 1f).setDuration(130).start()
                elevation = if (odak) dp(10).toFloat() else 0f
            }
            boya(false)
            setOnFocusChangeListener { _, o -> boya(o) }
            setOnClickListener { tik() }
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) }
        }
    }

    private fun guncelYaz(asama: Guncelleyici.Asama, mesaj: String) {
        (guncelSatir.tag as TextView).text = when (asama) {
            Guncelleyici.Asama.YOK -> "Yeni sürüm var mı diye bak"
            Guncelleyici.Asama.HAZIR -> if (mesaj.endsWith("hazır")) "$mesaj, kurmak için OK'a bas" else mesaj
            else -> mesaj
        }
    }

    private fun paylas() {
        val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(
            Intent.EXTRA_TEXT, "Altyazı TV: https://github.com/karadenizmehmet-debug/Xbx/releases/latest"
        )
        try {
            startActivity(Intent.createChooser(i, "Paylaş"))
        } catch (_: Exception) {
            testYazi.text = "Bu TV'de paylaşım uygulaması yok"
        }
    }

    private fun durumuYaz() {
        val izin = Settings.canDrawOverlays(this)
        adresYazi.text = ipAdresi() ?: "Ağ bağlantısı yok"
        yaz(sunucu, AltyaziServisi.sunucuCalisiyor,
            if (AltyaziServisi.sunucuCalisiyor) "Telefonu bekliyor (port ${AltyaziServisi.PORT})" else "Bağlantı servisi çalışmıyor")
        yaz(izinDurumu, izin, if (izin) "Üstte gösterme izni verildi" else "Üstte gösterme izni yok, altyazı görünmez")
        sonGelen.text = "Son gelen: ${AltyaziServisi.sonMesaj}"
        if (!testYazi.text.startsWith("Bu TV'de")) testYazi.text = "Okuma testi: ${AltyaziServisi.testSonucu}"
        val r = AltyaziServisi.testResmi
        if (r !== gosterilenResim) { gosterilenResim = r; testResim.setImageBitmap(r) }
    }

    private fun ipAdresi(): String? = try {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList() }
            .firstOrNull { it is Inet4Address && !it.isLoopbackAddress }
            ?.hostAddress
    } catch (_: Exception) { null }
}
