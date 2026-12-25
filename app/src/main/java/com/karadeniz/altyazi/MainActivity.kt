package com.karadeniz.altyazi

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.MaterialColors
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.slider.Slider
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.android.material.R as MR

class MainActivity : AppCompatActivity() {

    private lateinit var ayar: Ayarlar
    private lateinit var durumYazi: TextView
    private lateinit var durumNokta: View
    private lateinit var sonYazi: TextView
    private lateinit var tvSonuc: TextView
    private lateinit var orijinalYazi: TextView
    private lateinit var baslatDugme: ImageButton
    private lateinit var baslatYazi: TextView
    private lateinit var guncelSerit: LinearLayout
    private lateinit var guncelleyici: Guncelleyici
    private var sekme = 0
    private lateinit var tvAlan: EditText
    private val tv = TvGonderici()
    private lateinit var tvListesi: LinearLayout
    private lateinit var tvBilgi: TextView
    private val bulunanTvler = linkedMapOf<String, TvBulucu.TvCihaz>()
    private var bulucu: TvBulucu? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        ayar = Ayarlar(this)
        AppCompatDelegate.setDefaultNightMode(
            if (ayar.geceModu) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
        )
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        sekme = savedInstanceState?.getInt("sekme") ?: 0
        guncelleyici = Guncelleyici(this) { a, mesaj, _ -> guncelCiz(a, mesaj) }
        setContentView(arayuz())
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("sekme", sekme)
    }

    override fun onResume() {
        super.onResume()
        Durum.dinleyici = { s -> durumYazi.text = s; dugmeyiGuncelle() }
        Durum.sonCeviriDinleyici = { org, tr ->
            if (tr.isNotBlank()) {
                sonYazi.text = tr
                orijinalYazi.text = org
            }
        }
        dugmeyiGuncelle()
        guncelleyici.bak()
        sozlukDugmesi?.text = "Sözlüğü aç / düzenle (${Sozluk.al(this).boyut()})"
        bulunanTvler.clear()
        bulucu = TvBulucu(this, ::tvBulundu, ::tvKayboldu).also { it.baslat() }
        // Birkaç saniye içinde hiçbir şey bulunmazsa kullanıcıya söyle
        tvListesi.postDelayed({ if (bulunanTvler.isEmpty()) tvListesiniCiz() }, 5000)
    }

    override fun onPause() {
        super.onPause()
        bulucu?.durdur(); bulucu = null
        Durum.dinleyici = null
        Durum.sonCeviriDinleyici = null
    }

    override fun onDestroy() {
        tv.kapat()
        guncelleyici.kapat()
        super.onDestroy()
    }

    // ---------- Küçük yardımcılar ----------

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun renk(attr: Int): Int = MaterialColors.getColor(this, attr, Color.MAGENTA)

    private fun yuvarlak(renk: Int, yaricap: Int): GradientDrawable =
        GradientDrawable().apply { cornerRadius = dp(yaricap).toFloat(); setColor(renk) }

    private fun yazi(s: String, sp: Float = 14f, kalin: Boolean = false, soluk: Boolean = false) =
        TextView(this).apply {
            text = s
            textSize = sp
            setTextColor(renk(if (soluk) MR.attr.colorOnSurfaceVariant else MR.attr.colorOnSurface))
            if (kalin) setTypeface(typeface, Typeface.BOLD)
        }

    private fun ust(v: View, dpUst: Int): View {
        v.layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(dpUst) }
        return v
    }

    /** Yuvarlak köşeli, ince çerçeveli kart. */
    private fun kart(arka: Int, vararg icerik: View): View {
        val ic = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(18))
        }
        icerik.forEach { ic.addView(it) }
        return MaterialCardView(this).apply {
            radius = dp(22).toFloat()
            cardElevation = 0f
            setCardBackgroundColor(arka)
            strokeWidth = 0
            addView(ic)
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) }
        }
    }

    private fun yuzey() = renk(MR.attr.colorSurface)

    private fun baslik(ad: String, alt: String? = null): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(yazi(ad, 17f, kalin = true))
            if (alt != null) addView(yazi(alt, 13f, soluk = true).apply { setPadding(0, dp(2), 0, 0) })
            setPadding(0, 0, 0, dp(10))
        }

    private fun etiket(s: String) = yazi(s, 13f, soluk = true).apply { setPadding(0, dp(14), 0, dp(6)) }

    // ---------- Ekran ----------

    /** Üç sekme: Çevir (iş), Görünüm (altyazının nasıl durduğu), Ayarlar. Altta yüzen sekme çubuğu. */
    private fun arayuz(): View {
        val durum = durumSahnesi()
        val sayfalar = listOf(
            sayfa(durum, tvKarti(), kullanimKarti()),
            sayfa(gorunumKarti(), denemeKarti()),
            sayfa(secenekKarti(), sozlukKarti(), aralikKarti())
        )
        guncelSerit = LinearLayout(this)
        val ust = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(8), dp(18), dp(4))
            addView(ustBaslik())
            addView(guncelSerit)
        }
        val govde = FrameLayout(this)
        sayfalar.forEach { govde.addView(it) }
        val cubuk = sekmeCubugu(sayfalar)
        govde.addView(cubuk, FrameLayout.LayoutParams(-2, dp(64), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = dp(14) })
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(renk(android.R.attr.colorBackground))
            addView(ust)
            addView(govde, LinearLayout.LayoutParams(-1, 0, 1f))
            ViewCompat.setOnApplyWindowInsetsListener(this) { v, ins ->
                val b = ins.getInsets(
                    WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or WindowInsetsCompat.Type.ime()
                )
                v.setPadding(b.left, b.top, b.right, b.bottom)
                // Klavye açıkken çubuk yazı alanını örtmesin
                cubuk.visibility = if (ins.isVisible(WindowInsetsCompat.Type.ime())) View.GONE else View.VISIBLE
                ins
            }
        }
    }

    private fun sayfa(vararg icerik: View): View {
        val kok = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(8), dp(18), dp(100))
        }
        icerik.forEach { kok.addView(it) }
        kok.addView(yazi("© Mehmet Karadeniz, 2026-2027", 12f, soluk = true).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, 0)
        })
        return ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            addView(kok)
        }
    }

    private fun sekmeCubugu(sayfalar: List<View>): View {
        val cubuk = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = yuvarlak(renk(MR.attr.colorSurfaceVariant), 32).apply { setStroke(dp(1), renk(MR.attr.colorOutlineVariant)) }
            elevation = dp(12).toFloat()
            setPadding(dp(5), dp(5), dp(5), dp(5))
        }
        val parcalar = mutableListOf<Triple<LinearLayout, ImageView, TextView>>()
        fun sec(n: Int) {
            sekme = n
            sayfalar.forEachIndexed { i, s -> s.visibility = if (i == n) View.VISIBLE else View.GONE }
            parcalar.forEachIndexed { i, (kutu, ikon, ad) ->
                val r = renk(if (i == n) MR.attr.colorPrimary else MR.attr.colorOnSurfaceVariant)
                kutu.background = if (i == n) yuvarlak(renk(MR.attr.colorSecondaryContainer), 27) else null
                kutu.isSelected = i == n
                ikon.imageTintList = ColorStateList.valueOf(r)
                ad.setTextColor(r)
            }
        }
        listOf("Çevir" to R.drawable.ios_oynat, "Görünüm" to R.drawable.ios_yazi, "Ayarlar" to R.drawable.ios_ayar)
            .forEachIndexed { i, (ad, ikon) ->
                val resim = ImageView(this).apply { setImageResource(ikon) }
                val metin = yazi(ad, 11f, kalin = true).apply { gravity = Gravity.CENTER }
                val kutu = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    contentDescription = ad
                    addView(resim, LinearLayout.LayoutParams(dp(23), dp(23)))
                    addView(metin)
                    setOnClickListener { sec(i) }
                }
                parcalar.add(Triple(kutu, resim, metin))
                cubuk.addView(kutu, LinearLayout.LayoutParams(dp(98), -1))
            }
        sec(sekme)
        return cubuk
    }

    private fun guncelCiz(asama: Guncelleyici.Asama, mesaj: String) {
        guncelSerit.removeAllViews()
        if (asama == Guncelleyici.Asama.YOK) return
        val hazir = asama == Guncelleyici.Asama.HAZIR || asama == Guncelleyici.Asama.IZIN_GEREKLI
        guncelSerit.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(52)
            setPadding(dp(18), dp(8), dp(10), dp(8))
            background = yuvarlak(renk(MR.attr.colorSecondaryContainer), 18)
            addView(yazi(mesaj, 15f), LinearLayout.LayoutParams(0, -2, 1f))
            if (hazir) addView(yazi("Güncelle", 15f, kalin = true).apply {
                setTextColor(renk(MR.attr.colorOnPrimary))
                background = yuvarlak(renk(MR.attr.colorPrimary), 18)
                setPadding(dp(16), dp(8), dp(16), dp(8))
            })
            if (hazir || asama == Guncelleyici.Asama.HATA) setOnClickListener { guncelleyici.dokun() }
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6); bottomMargin = dp(6) })
    }

    /** Üst başlık: ad + sürüm, gece/gündüz, paylaş. */
    private fun ustBaslik(): View {
        val satir = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(4), 0, dp(4))
        }
        satir.addView(yazi("Altyazı", 32f, kalin = true))
        satir.addView(
            // Sürüme dokununca güncelleme denetlenir
            yazi("v${BuildConfig.VERSION_NAME}", 14f, soluk = true).apply {
                gravity = Gravity.CENTER
                minHeight = dp(44)
                setPadding(dp(10), 0, dp(10), 0)
                contentDescription = "Sürüm ${BuildConfig.VERSION_NAME}, güncellemeyi denetle"
                setOnClickListener { guncelleyici.dokun() }
            },
            LinearLayout.LayoutParams(-2, -2)
        )
        satir.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        satir.addView(
            ikonDugme(
                if (ayar.geceModu) R.drawable.ios_gunes else R.drawable.ios_ay,
                if (ayar.geceModu) "Gündüz moduna geç" else "Gece moduna geç"
            ) {
                ayar.geceModu = !ayar.geceModu
                AppCompatDelegate.setDefaultNightMode(
                    if (ayar.geceModu) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
                )
            },
            LinearLayout.LayoutParams(dp(44), dp(44)).apply { marginEnd = dp(8) }
        )
        satir.addView(
            ikonDugme(R.drawable.ios_paylas, "Paylaş") { paylas() },
            LinearLayout.LayoutParams(dp(44), dp(44))
        )
        return satir
    }

    private fun ikonDugme(ikon: Int, aciklama: String, tik: () -> Unit) = ImageButton(this).apply {
        setImageResource(ikon)
        imageTintList = ColorStateList.valueOf(renk(MR.attr.colorPrimary))
        contentDescription = aciklama
        scaleType = android.widget.ImageView.ScaleType.CENTER
        background = RippleDrawable(
            ColorStateList.valueOf(Color.argb(50, 128, 128, 128)),
            GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(renk(MR.attr.colorSurface)) },
            null
        )
        setOnClickListener { tik() }
    }

    /** Oyun ekranı gibi duran sahne: ortada başlat, altta son çeviri kullanıcının seçtiği yazıyla. */
    private fun durumSahnesi(): View {
        durumNokta = View(this)
        durumYazi = yazi("Hazır", 14f, kalin = true).apply { setTextColor(Color.WHITE) }
        val durumSatiri = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(16), dp(18), 0)
            addView(durumNokta, LinearLayout.LayoutParams(dp(9), dp(9)).apply { marginEnd = dp(9) })
            addView(durumYazi, LinearLayout.LayoutParams(0, -2, 1f))
        }
        baslatDugme = ImageButton(this).apply {
            setImageResource(R.drawable.ios_oynat)
            imageTintList = ColorStateList.valueOf(Color.rgb(40, 36, 96))
            setPadding(dp(24), dp(24), dp(20), dp(24))
            scaleType = ImageView.ScaleType.FIT_CENTER
            background = RippleDrawable(
                ColorStateList.valueOf(Color.argb(60, 88, 86, 214)),
                GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.WHITE) }, null
            )
            setOnClickListener { baslatDurdur() }
        }
        baslatYazi = yazi("", 16f, kalin = true).apply { setTextColor(Color.WHITE); gravity = Gravity.CENTER }
        val orta = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            addView(baslatDugme, LinearLayout.LayoutParams(dp(80), dp(80)))
            addView(baslatYazi, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(10) })
        }
        orijinalYazi = yazi("", 13f).apply {
            setTextColor(Color.argb(190, 255, 255, 255)); gravity = Gravity.CENTER; maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        sonYazi = yazi("Son çeviri burada görünür", 17f).apply {
            gravity = Gravity.CENTER
            maxLines = 2
            setTextColor(ayar.yaziRengi)
            typeface = YaziTipleri.getir(this@MainActivity, ayar.yaziTipi)
            setPadding(dp(12), dp(6), dp(12), dp(6))
            background = yuvarlak(ayar.arkaArgb(), 8)
        }
        val altyazi = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(16), 0, dp(16), dp(18))
            addView(orijinalYazi)
            addView(sonYazi, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(4) })
        }
        val sahne = FrameLayout(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR, intArrayOf(Color.rgb(112, 92, 230), Color.rgb(52, 45, 140), Color.rgb(22, 20, 62))
            ).apply { cornerRadius = dp(28).toFloat() }
            addView(durumSatiri, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))
            addView(orta, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER).apply { bottomMargin = dp(14) })
            addView(altyazi, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        }
        // Remote Play başlatmadan: ekranın fotoğrafını çek, çeviriyi telefonda gör
        val foto = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(60)
            setPadding(dp(18), 0, dp(16), 0)
            background = RippleDrawable(ColorStateList.valueOf(Color.argb(40, 128, 128, 128)), yuvarlak(yuzey(), 22), null)
            fun ikon(r: Int, renk: Int) = ImageView(this@MainActivity).apply { setImageResource(r); imageTintList = ColorStateList.valueOf(renk) }
            addView(ikon(R.drawable.ios_kamera, renk(MR.attr.colorPrimary)), LinearLayout.LayoutParams(dp(24), dp(24)).apply { marginEnd = dp(14) })
            addView(yazi("Ekranın fotoğrafını çevir", 16f), LinearLayout.LayoutParams(0, -2, 1f))
            addView(ikon(R.drawable.ios_sag, renk(MR.attr.colorOutline)), LinearLayout.LayoutParams(dp(18), dp(18)))
            setOnClickListener { startActivity(Intent(this@MainActivity, FotoCeviriActivity::class.java)) }
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(sahne, LinearLayout.LayoutParams(-1, dp(290)))
            addView(foto, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12); bottomMargin = dp(12) })
        }
    }

    private fun tvKarti(): View {
        val giris = TextInputLayout(this).apply {
            hint = "TV adresi (IP veya IP:port)"
            helperText = "Boş bırakırsan yalnızca telefonda gösterilir"
            val r = dp(14).toFloat()
            setBoxCornerRadii(r, r, r, r)
        }
        tvAlan = TextInputEditText(giris.context).apply {
            setText(ayar.tvAdresi)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            isSingleLine = true
        }
        giris.addView(tvAlan)

        val test = MaterialButton(this).apply {
            text = "TV'ye test altyazısı gönder"
            isAllCaps = false
            cornerRadius = dp(14)
            backgroundTintList = ColorStateList.valueOf(renk(MR.attr.colorSecondaryContainer))
            setTextColor(renk(MR.attr.colorOnSecondaryContainer))
            setOnClickListener {
                ayar.tvAdresi = tvAlan.text.toString()
                if (ayar.tvAdresi.isBlank()) { kisa("Önce TV adresini yaz."); return@setOnClickListener }
                tvSonuc.text = "Test gönderiliyor…"
                tvSonuc.visibility = View.VISIBLE
                tv.gonder(
                    ayar.tvAdresi, "Test altyazı: Merhaba! (Altyazı v${BuildConfig.VERSION_NAME})", "Test",
                    ayar.stilJson(), 5000
                ) { ok, bilgi ->
                    runOnUiThread {
                        tvSonuc.text = when {
                            ok -> "TV yanıt verdi ✓  (5 sn test yazısı görünmeli)"
                            bilgi == "HTTP 503" -> "TV'ye ulaşıldı ama TV'de katman izni yok."
                            else -> "TV'ye ulaşılamadı: $bilgi"
                        }
                    }
                }
            }
        }
        tvSonuc = yazi("", 13f, soluk = true).apply {
            visibility = View.GONE
            setPadding(dp(4), dp(8), 0, 0)
        }
        tvBilgi = yazi("Ağdaki TV'ler aranıyor…", 13f, soluk = true).apply { setPadding(dp(4), 0, 0, dp(6)) }
        tvListesi = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val kaydir = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(tvListesi)
        }
        return kart(
            yuzey(),
            baslik("Android TV", "TV'deki Altyazı uygulaması açık olmalı"),
            tvBilgi, kaydir, ust(giris, 10), ust(test, 10), tvSonuc
        )
    }

    // ---------- TV bulma (IP yazmadan) ----------

    private fun tvBulundu(c: TvBulucu.TvCihaz) {
        bulunanTvler[c.ad] = c
        // Kayıtlı TV'nin IP'si değiştiyse sessizce güncelle; hiç TV seçilmemişse ilk bulunanı seç
        if (c.ad == ayar.tvAdi && c.adres != ayar.tvAdresi) tvSec(c, bildir = false)
        else if (ayar.tvAdresi.isBlank()) tvSec(c, bildir = true)
        tvListesiniCiz()
    }

    private fun tvSec(c: TvBulucu.TvCihaz, bildir: Boolean) {
        ayar.tvAdi = c.ad
        ayar.tvAdresi = c.adres
        tvAlan.setText(c.adres)
        if (bildir) kisa("TV seçildi: ${c.ad}")
        tvListesiniCiz()
    }

    private fun tvListesiniCiz() {
        tvListesi.removeAllViews()
        tvBilgi.text = if (bulunanTvler.isEmpty())
            "Ağda TV bulunamadı. TV'de Altyazı açık mı, aynı Wi-Fi'da mı?"
        else "Ağdaki TV'ler (dokunup seç):"
        bulunanTvler.values.forEach { c ->
            val secili = c.adres == ayar.tvAdresi
            val t = TextView(this).apply {
                text = (if (secili) "✓ " else "") + c.ad
                textSize = 14f
                setPadding(dp(16), dp(10), dp(16), dp(10))
                background = yuvarlak(renk(if (secili) MR.attr.colorPrimary else MR.attr.colorSurfaceVariant), 22)
                setTextColor(renk(if (secili) MR.attr.colorOnPrimary else MR.attr.colorOnSurfaceVariant))
                setOnClickListener { tvSec(c, bildir = true) }
            }
            tvListesi.addView(t, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(8) })
        }
    }

    private fun tvKayboldu(ad: String) {
        if (bulunanTvler.remove(ad) != null) tvListesiniCiz()
    }

    private fun secenekKarti(): View {
        val telefonda = anahtar("Telefonda da göster", "Çeviri telefon ekranında da görünür", ayar.telefondaGoster) {
            ayar.telefondaGoster = it
        }
        val cevrimici = anahtar(
            "Çevrimiçi çeviri", "Daha doğal çeviri; internet gerekir", ayar.cevrimici
        ) { ayar.cevrimici = it }
        val sansur = anahtar(
            "Küfür sansürü", "Küfürler yıldızlanır (s*****)", ayar.sansur
        ) { ayar.sansur = it }
        return kart(yuzey(), baslik("Seçenekler"), telefonda, cevrimici, sansur)
    }

    /** Sözlük: sabit çevirileri aç/kapat, düzenleme ekranına git. */
    private fun sozlukKarti(): View {
        val kullan = anahtar(
            "Sözlüğü kullan", "Kayıtlı yazılar çevirmene sorulmadan, hep aynı çevrilir", ayar.sozlukAcik
        ) { ayar.sozlukAcik = it }
        val ac = MaterialButton(this).apply {
            text = "Sözlüğü aç / düzenle (${Sozluk.al(this@MainActivity).boyut()})"
            setOnClickListener { startActivity(Intent(this@MainActivity, SozlukActivity::class.java)) }
        }
        sozlukDugmesi = ac
        return kart(yuzey(), baslik("Sözlük", "Health, Stones gibi hep aynı yazıları bir kez kaydeder; yanlışı sen düzeltirsin"), kullan, ust(ac, 8))
    }

    private var sozlukDugmesi: MaterialButton? = null

    /** Deneme: Xbox bağlı olmadan TV'de altyazı / telefon / bildirim görünümünü örnek metinle gösterir. */
    private fun denemeKarti(): View {
        fun adres(): String? {
            ayar.tvAdresi = tvAlan.text.toString()
            return ayar.tvAdresi.takeIf { it.isNotBlank() } ?: run { kisa("Önce TV'yi seç ya da adresini yaz."); null }
        }
        fun altyazi() { adres()?.let { tv.gonder(it, Deneme.ALTYAZI_METNI, "", ayar.stilJson(), 15000) } }
        fun telefon() {
            adres()?.let { tv.gonderBloklar(it, Alan.TELEFON.id, Deneme.telefon(ayar.alanBolge(Alan.TELEFON), ayar.alanBoyut(Alan.TELEFON) / 100.0), ayar.stilJson()) }
        }
        fun bildirim() {
            adres()?.let { tv.gonderBloklar(it, Alan.BILDIRIM.id, Deneme.bildirim(ayar.alanBolge(Alan.BILDIRIM), ayar.alanBoyut(Alan.BILDIRIM) / 100.0), ayar.stilJson()) }
        }
        fun temizle() {
            val a = ayar.tvAdresi
            if (a.isBlank()) return
            tv.gonder(a, "", "")
            tv.gonderBloklar(a, Alan.TELEFON.id, org.json.JSONArray(), null)
            tv.gonderBloklar(a, Alan.BILDIRIM.id, org.json.JSONArray(), null)
        }
        fun dugme(ad: String, dolu: Boolean, tik: () -> Unit) =
            (if (dolu) MaterialButton(this) else MaterialButton(this, null, MR.attr.materialButtonOutlinedStyle)).apply {
                text = ad
                setOnClickListener { tik() }
            }
        fun satir(vararg d: View) = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            d.forEachIndexed { i, v ->
                addView(v, LinearLayout.LayoutParams(0, -2, 1f).apply { if (i > 0) marginStart = dp(8) })
            }
        }
        fun boyutKaydirici(a: Alan): View {
            val baslik = yazi("", 13f)
            fun yaz(n: Int) { baslik.text = "${a.ad} çeviri boyutu: %$n" }
            yaz(ayar.alanBoyut(a))
            val k = Slider(this).apply {
                isTickVisible = false
                valueFrom = 80f; valueTo = 250f; stepSize = 5f
                value = ayar.alanBoyut(a).toFloat().coerceIn(80f, 250f)
                addOnChangeListener { _, v, kullanici ->
                    if (!kullanici) return@addOnChangeListener
                    ayar.alanBoyutYaz(a, v.toInt()); yaz(v.toInt())
                    if (a == Alan.TELEFON) telefon() else bildirim()
                }
            }
            return LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, dp(10), 0, 0)
                addView(baslik); addView(k)
            }
        }
        return kart(
            yuzey(),
            baslik("TV'de dene", "Xbox bağlı olmadan TV'de nasıl göründüğüne bak. Önce Çevir sekmesinden TV'yi seç"),
            satir(dugme("Altyazı", true) { altyazi() }, dugme("Telefon", true) { telefon() }, dugme("Bildirim", true) { bildirim() }),
            ust(satir(dugme("Hepsini göster", false) { altyazi(); telefon(); bildirim() }, dugme("Temizle", false) { temizle() }), 8),
            boyutKaydirici(Alan.TELEFON),
            boyutKaydirici(Alan.BILDIRIM),
            yazi("Örnekler okuma bölgelerine yerleşir; yazı tipi, renk ve TV hizalaması ayarları uygulanır. Örnek TV'de 15–20 sn kalır.", 12f, soluk = true)
                .apply { setPadding(0, dp(10), 0, 0) }
        )
    }

    /** Başlık + açıklama solda, anahtar sağda. Anahtar satırın `tag`'inde. */
    private fun anahtar(
        ad: String, aciklama: String, acik: Boolean, etkin: Boolean = true, degisti: (Boolean) -> Unit
    ): View {
        val sw = MaterialSwitch(this).apply {
            isChecked = acik
            isEnabled = etkin
            setOnCheckedChangeListener { _, b -> degisti(b) }
        }
        val metin = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(yazi(ad, 15f))
            addView(yazi(aciklama, 12f, soluk = true).apply { setPadding(0, dp(1), 0, 0) })
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, dp(8))
            alpha = if (etkin) 1f else 0.45f
            tag = sw
            addView(metin, LinearLayout.LayoutParams(0, -2, 1f))
            addView(sw)
            setOnClickListener { if (sw.isEnabled) sw.toggle() }
        }
    }

    private val yaziRenkleri = intArrayOf(
        Color.WHITE, Color.rgb(255, 235, 59), Color.rgb(129, 212, 250),
        Color.rgb(165, 214, 167), Color.rgb(255, 183, 77), Color.rgb(244, 143, 177), Color.BLACK
    )
    private val arkaRenkleri = intArrayOf(
        Color.BLACK, Color.rgb(66, 66, 66), Color.rgb(13, 30, 80),
        Color.rgb(90, 20, 20), Color.rgb(20, 70, 40), Color.WHITE
    )

    /** Altyazı görünümü: önizleme, boyut, yazı tipi, renkler, şeffaflık. */
    private fun gorunumKarti(): View {
        val onizleme = TextView(this).apply {
            text = "Örnek altyazı metni"
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(7), dp(14), dp(7))
            background = GradientDrawable().apply { cornerRadius = dp(8).toFloat() }
        }
        val sahne = FrameLayout(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR, intArrayOf(Color.rgb(84, 110, 122), Color.rgb(28, 38, 43))
            ).apply { cornerRadius = dp(16).toFloat() }
            minimumHeight = dp(120)
            addView(onizleme, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM).apply {
                bottomMargin = dp(16)
            })
        }
        fun yenile(bildir: Boolean = true) {
            onizleme.textSize = ayar.yaziBoyutu.toFloat()
            onizleme.setTextColor(ayar.yaziRengi)
            onizleme.typeface = YaziTipleri.getir(this, ayar.yaziTipi)
            (onizleme.background as GradientDrawable).setColor(ayar.arkaArgb())
            sonYazi.setTextColor(ayar.yaziRengi)
            sonYazi.typeface = onizleme.typeface
            sonYazi.background = yuvarlak(ayar.arkaArgb(), 8)
            if (bildir) {
                if (Durum.calisiyor) Durum.stilDinleyici?.invoke()
                else {
                    // Servis kapalıyken de ayar TV'de görülsün
                    ayar.tvAdresi = tvAlan.text.toString()
                    if (ayar.tvAdresi.isNotBlank())
                        tv.gonder(ayar.tvAdresi, "Örnek altyazı metni", "", ayar.stilJson(), 2500)
                }
            }
        }
        yenile(false)

        val tipler = pillGrubu(YaziTipleri.liste, ayar.yaziTipi, esit = false, tipli = true) {
            ayar.yaziTipi = it; yenile()
        }
        val not = yazi(
            "Yer ve genişlik: uygulama çalışırken sağ üstteki \"Kutu\" ile Türkçe altyazının görüneceği alanı çiz. " +
                "Yazı sığmazsa kendiliğinden küçülür; boyut en büyük değerdir.",
            12f, soluk = true
        ).apply { setPadding(0, dp(12), 0, 0) }

        return kart(
            yuzey(),
            baslik("Altyazı görünümü", "Telefonda ve TV'de görünen yazı"),
            sahne,
            kaydirici("Yazı boyutu", 12, 44, ayar.yaziBoyutu) { ayar.yaziBoyutu = it; yenile() },
            etiket("Yazı tipi"), tipler,
            renkSatiri("Yazı rengi", yaziRenkleri, ayar.yaziRengi) { ayar.yaziRengi = it; yenile() },
            renkSatiri("Arka plan rengi", arkaRenkleri, ayar.arkaRengi) { ayar.arkaRengi = it; yenile() },
            kaydirici("Arka plan opaklığı", 0, 100, ayar.arkaOpaklik, "%") { ayar.arkaOpaklik = it; yenile() },
            not
        )
    }

    private fun aralikKarti(): View = kart(
        yuzey(),
        baslik("Okuma aralığı", "Hızlı seçenek altyazıyı daha çabuk yakalar, pili daha çok harcar"),
        pillGrubu(
            listOf("300" to "Hızlı", "450" to "Normal", "800" to "Pil dostu"),
            ayar.aralikMs.toString(), esit = true, tipli = false
        ) { ayar.aralikMs = it.toLong() }
    )

    private fun kullanimKarti(): View {
        val adimlar = listOf(
            "TV'de Altyazı'yı aç, yukarıdaki listeden TV'yi seç.",
            "Başlat'a bas, Microsoft hesabınla giriş yap ve Xbox'ı seç (Remote Play).",
            "Altında \"Bölge\" ile altyazı, telefon ve bildirim alanlarının okunacağı yeri çiz.",
            "Xbox'sız denemek için Görünüm sekmesindeki Deneme kartını kullan."
        )
        val liste = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        adimlar.forEachIndexed { i, s ->
            val no = yazi("${i + 1}", 13f, kalin = true).apply {
                gravity = Gravity.CENTER
                setTextColor(renk(MR.attr.colorOnPrimaryContainer))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(renk(MR.attr.colorPrimaryContainer))
                }
            }
            liste.addView(
                LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, dp(5), 0, dp(5))
                    addView(no, LinearLayout.LayoutParams(dp(26), dp(26)).apply { marginEnd = dp(12) })
                    addView(yazi(s, 14f), LinearLayout.LayoutParams(0, -2, 1f))
                }
            )
        }
        return kart(
            yuzey(),
            baslik("Nasıl kullanılır"),
            liste,
            yazi("İlk çalıştırmada çeviri modeli (~30 MB) iner; sonra internetsiz de çalışır.", 12f, soluk = true)
                .apply { setPadding(0, dp(10), 0, 0) }
        )
    }

    // ---------- Bileşenler ----------

    /** Yuvarlak seçim düğmeleri. `esit` = satırı eşit paylaş, aksi halde yana kayar. */
    private fun pillGrubu(
        secenekler: List<Pair<String, String>>, secili: String, esit: Boolean, tipli: Boolean,
        sec: (String) -> Unit
    ): View {
        val satir = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val pillar = mutableListOf<Pair<String, TextView>>()
        fun boya(t: TextView, acik: Boolean) {
            t.background = yuvarlak(renk(if (acik) MR.attr.colorPrimary else MR.attr.colorSurfaceVariant), 22)
            t.setTextColor(renk(if (acik) MR.attr.colorOnPrimary else MR.attr.colorOnSurfaceVariant))
        }
        secenekler.forEach { (id, ad) ->
            val t = TextView(this).apply {
                text = ad
                textSize = 14f
                gravity = Gravity.CENTER
                setPadding(dp(16), dp(10), dp(16), dp(10))
                if (tipli) typeface = YaziTipleri.getir(this@MainActivity, id)
            }
            boya(t, id == secili)
            t.setOnClickListener {
                pillar.forEach { (k, v) -> boya(v, k == id) }
                sec(id)
            }
            pillar.add(id to t)
            val p = if (esit) LinearLayout.LayoutParams(0, -2, 1f) else LinearLayout.LayoutParams(-2, -2)
            p.marginEnd = dp(8)
            satir.addView(t, p)
        }
        return if (esit) satir else HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(satir)
        }
    }

    private fun kaydirici(
        ad: String, enAz: Int, enCok: Int, deger: Int, birim: String = "", degisti: (Int) -> Unit
    ): View {
        val sayi = yazi("$deger$birim", 14f, kalin = true).apply { setTextColor(renk(MR.attr.colorPrimary)) }
        val ustSatir = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(yazi(ad, 13f, soluk = true), LinearLayout.LayoutParams(0, -2, 1f))
            addView(sayi)
            setPadding(0, dp(14), 0, 0)
        }
        val s = Slider(this).apply {
                isTickVisible = false
            stepSize = 1f
            valueFrom = enAz.toFloat()
            valueTo = enCok.toFloat()
            value = deger.toFloat()
            addOnChangeListener { _, v, kullanici ->
                sayi.text = "${v.toInt()}$birim"
                if (kullanici) degisti(v.toInt())
            }
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(ustSatir)
            addView(s)
        }
    }

    private fun renkSatiri(ad: String, renkler: IntArray, secili: Int, degisti: (Int) -> Unit): View {
        val kutu = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        kutu.addView(etiket(ad))
        val satir = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun ciz(v: View, dolgu: Int, sec: Boolean) {
            v.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(dolgu)
                setStroke(
                    dp(if (sec) 3 else 1),
                    if (sec) renk(MR.attr.colorPrimary) else renk(MR.attr.colorOutline)
                )
            }
        }
        renkler.forEach { r ->
            val nokta = View(this)
            ciz(nokta, r, r == secili)
            nokta.setOnClickListener {
                for (i in 0 until satir.childCount) ciz(satir.getChildAt(i), renkler[i], false)
                ciz(nokta, r, true)
                degisti(r)
            }
            satir.addView(nokta, LinearLayout.LayoutParams(dp(38), dp(38)).apply { marginEnd = dp(10) })
        }
        kutu.addView(satir)
        return kutu
    }

    private fun dugmeyiGuncelle() {
        val calisiyor = Durum.calisiyor
        // Düğme her iki durumda da oyun ekranını açar; durdurma oradadır
        baslatYazi.text = if (calisiyor) "Oyuna dön" else "Başlat"
        baslatDugme.contentDescription = baslatYazi.text
        durumNokta.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(if (calisiyor) Color.rgb(52, 199, 89) else Color.argb(150, 255, 255, 255))
        }
    }

    // ---------- Eylemler ----------

    private fun baslatDurdur() {
        ayar.tvAdresi = tvAlan.text.toString()
        // Uygulama içi Remote Play: ekran kaydı ve üstte gösterme izni gerekmez
        startActivity(Intent(this, UzaktanOynatActivity::class.java))
    }

    private fun paylas() {
        val i = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(
                Intent.EXTRA_TEXT,
                "Altyazı – Xbox altyazılarını Türkçeye çeviren uygulama:\nhttps://github.com/karadenizmehmet-debug/Xbx/releases"
            )
        }
        startActivity(Intent.createChooser(i, "Paylaş"))
    }

    private fun kisa(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()
}
