package com.Lumos.gearnote

import android.content.Context
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.text.method.DigitsKeyListener
import android.util.Log
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.AdapterView
import android.widget.TextView
import android.widget.Toast
import androidx.core.os.bundleOf
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withStarted
import androidx.room.withTransaction
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

// 2. ekran: Araç Bilgileri formu. Hem yeni araç eklemek hem de var olan aracı güncellemek için kullanılır.
//
// Katalogdan seçim: Marka -> Model -> Üretim Yılı -> Motor -> Çekiş. Her seçim bir sonrakini daraltır.
// Model için katalogda kasa bilgisi yoksa yıl ve motor elle yazılır, çekiş genel listeden seçilir.
// "Aracım listede yok" işaretlenirse marka ve model de elle yazılır, araç tipi ayrıca seçilir.
class AracEkleEkrani : Fragment(R.layout.ekran_arac_ekle) {

    companion object {
        private const val ARG_ARAC_ID = "aracId"

        // Formu bu aracın bilgileriyle dolu açar; Kaydet aracı günceller.
        fun guncelle(aracId: Long) = AracEkleEkrani().apply {
            arguments = bundleOf(ARG_ARAC_ID to aracId)
        }

        private const val LISTEDE_YOK = "Listede yok"
        private const val MOTOR_LISTEDE_YOK = "Listede yok, elle yazacağım"
        private const val BILMIYORUM = "Bilmiyorum"
        private const val MOTOR_IPUCU = "Emin değilseniz ruhsatınızdaki silindir hacmi ve motor gücüne bakın."

        // Motor elle yazılırken: hacim sayı olarak, yakıt listeden. Kayıtta "1.6 Dizel" / "650 cc Benzin" / "Elektrik" olur.
        private const val ELEKTRIK = "Elektrik"
        private val YAKITLAR = listOf("Benzin", "Dizel", "LPG", "Hibrit", ELEKTRIK)
        // Motosiklette dizel ve LPG sorulmaz (testçi geri bildirimi)
        private val MOTOSIKLET_YAKITLARI = listOf("Benzin", "Hibrit", ELEKTRIK)
        private val OTOMOBIL_HACIM_LT = 0.6..10.0   // litre
        private val MOTOSIKLET_HACIM_CC = 50..3000  // cc
        // Kayıtlı elle motoru güncelleme ekranında geri bölmek için: "1.6 Dizel", "650 cc Benzin", "Elektrik"
        private val ELLE_MOTOR_DESENI = Regex("""^(?:(\d+(?:\.\d+)?)\s*(cc)?\s+)?(Benzin|Dizel|LPG|Hibrit|Elektrik)$""")

        // Ekran döndürülünce seçimleri geri yüklemek için
        private const val K_MARKA = "marka"; private const val K_MODEL = "model"
        private const val K_MOTOR = "motor"; private const val K_ELLE_MOTOR = "elleMotor"
        private const val K_PAKET = "paket"; private const val K_MOTOR_BILINMIYOR = "motorBilinmiyor"
        private const val K_TIP = "tip"

        // Motor listesindeki satır: "320d – 2.0 Dizel, 190 hp"   (elektrikli: "eDrive40 – Elektrik, 340 hp")
        fun motorEtiketi(motor: Motor): String {
            val hacim = motor.hacimCc?.let { String.format(java.util.Locale.US, "%.1f ", it / 1000.0) }.orEmpty()
            val guc = motor.gucHp?.let { ", $it hp" }.orEmpty()
            // Motor adı sadece hacimse ("1.6") tekrar yazılmaz: "1.6 Benzin, 110 hp"
            if (motor.ad == hacim.trim() || motor.ad == motor.yakit) return "$hacim${motor.yakit}$guc"
            return "${motor.ad} – $hacim${motor.yakit}$guc"
        }
    }

    // Güncelleme modundaysa güncellenen aracın id'si, yeni araç ekleniyorsa null
    private val guncellenenId: Long?
        get() = arguments?.takeIf { it.containsKey(ARG_ARAC_ID) }?.getLong(ARG_ARAC_ID)

    // Menüde "Araç Ekle" sadece yeni araç eklenirken kırmızı görünsün diye
    val guncellemeModu: Boolean get() = guncellenenId != null

    private val db by lazy { Veritabani.getir(requireContext()) }

    // ---------- Seçim durumu ----------
    private var markalar: List<Marka> = emptyList()
    private var secilenTip: String? = null  // Marka listesinde "Otomobiller" / "Motosikletler" başlığından seçildi
    private var secilenMarka: Marka? = null
    private var secilenModel: Model? = null
    private var kasalar: List<Kasa> = emptyList()
    private var secilenKasa: Kasa? = null
    private var secilenYil: Int? = null
    private var motorlar: List<Motor> = emptyList()
    private var secilenMotor: Motor? = null
    private var motorElle = true            // Motor elle mi yazılıyor (katalogda yok ya da "Listede yok" seçildi)
    private var motorBilinmiyor = false     // Motor listesinden "Bilmiyorum" seçildi
    private var paketler: List<Paket> = emptyList()
    private var secilenPaket: Paket? = null // null: paket yok ya da "Bilmiyorum"
    private var cekisSecenekleri: List<String> = emptyList()

    // Kod kutulara yazı yazarken "kullanıcı değiştirdi" sanıp seçimleri sıfırlamasın diye
    private var programatik = false
    private var kaydediliyor = false        // Kaydet'e basıldı, kayıt sürüyor (çift kaydı önler)

    // ---------- Görünümler ----------
    private lateinit var kok: View
    private val cbListedeYok get() = kok.findViewById<MaterialCheckBox>(R.id.cbListedeYok)
    private val actMarka get() = kok.findViewById<MaterialAutoCompleteTextView>(R.id.actMarka)
    private val actModel get() = kok.findViewById<MaterialAutoCompleteTextView>(R.id.actModel)
    private val tgElleTip get() = kok.findViewById<MaterialButtonToggleGroup>(R.id.tgElleTip)
    private val tgSanziman get() = kok.findViewById<MaterialButtonToggleGroup>(R.id.tgSanziman)
    private val actYil get() = kok.findViewById<MaterialAutoCompleteTextView>(R.id.actYil)
    private val actMotor get() = kok.findViewById<MaterialAutoCompleteTextView>(R.id.actMotor)
    private val actYakit get() = kok.findViewById<MaterialAutoCompleteTextView>(R.id.actYakit)
    private val actPaket get() = kok.findViewById<MaterialAutoCompleteTextView>(R.id.actPaket)
    private val actCekis get() = kok.findViewById<MaterialAutoCompleteTextView>(R.id.actCekis)
    private val etKm get() = kok.findViewById<TextInputEditText>(R.id.etKm)
    private fun til(id: Int) = kok.findViewById<TextInputLayout>(id)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        kok = view

        etKm.addTextChangedListener(BinlikNoktaIzleyici(etKm))
        dinleyicileriKur()
        view.findViewById<MaterialButton>(R.id.btnKaydet).setOnClickListener { kaydet() }
        if (guncellemeModu) view.findViewById<TextView>(R.id.tvBaslik).text = "Aracı Güncelle"

        viewLifecycleOwner.lifecycleScope.launch {
            markalar = db.katalog().markalar()
            when {
                // Ekran döndürüldü: kutulardaki yazılar zaten duruyor, sadece seçimleri geri yükle
                savedInstanceState != null -> secimleriGeriYukle(savedInstanceState)
                // Güncelleme: aracın bilgileriyle doldur
                guncellemeModu -> aracBilgileriyleDoldur(guncellenenId!!)
                // Yeni araç: boş form
                else -> katalogModunaGec()
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        secilenMarka?.let { outState.putInt(K_MARKA, it.id) }
        secilenModel?.let { outState.putInt(K_MODEL, it.id) }
        secilenMotor?.let { outState.putInt(K_MOTOR, it.id) }
        secilenPaket?.let { outState.putInt(K_PAKET, it.id) }
        outState.putBoolean(K_ELLE_MOTOR, motorElle)
        outState.putBoolean(K_MOTOR_BILINMIYOR, motorBilinmiyor)
        secilenTip?.let { outState.putString(K_TIP, it) }
    }

    // =====================================================================
    // Dinleyiciler: seçimler ve kullanıcının yazdıkları
    // =====================================================================

    private fun dinleyicileriKur() {
        // "Aracım listede yok"
        cbListedeYok.setOnCheckedChangeListener { _, isaretli ->
            if (programatik) return@setOnCheckedChangeListener
            if (isaretli) elleModaGec() else katalogModunaGec()
        }

        // Marka seçildi
        actMarka.onItemClickListener = AdapterView.OnItemClickListener { parent, _, pos, _ ->
            @Suppress("UNCHECKED_CAST")
            val secenek = parent.getItemAtPosition(pos) as Secenek<Marka>
            when (secenek.ozel) {
                // Başlık: o tipin markalarını göster
                OzelSecenek.OTOMOBILLER -> viewLifecycleOwner.lifecycleScope.launch { tipSec(AracTipleri.OTOMOBIL) }
                OzelSecenek.MOTOSIKLETLER -> viewLifecycleOwner.lifecycleScope.launch { tipSec(AracTipleri.MOTOSIKLET) }
                // "‹ Tüm markalar": başlıklara geri dön
                OzelSecenek.GERI -> { secilenTip = null; markaBasliklariniGoster(acik = true) }
                // "Listede yok" -> elle mod (tip seçildiyse o tip kullanılır)
                OzelSecenek.LISTEDE_YOK -> cbListedeYok.isChecked = true
                else -> secenek.deger?.let { marka -> viewLifecycleOwner.lifecycleScope.launch { markaSec(marka) } }
            }
        }
        // Kullanıcı seçili markanın yazısını değiştirirse seçim bozulur
        actMarka.yaziDegisince {
            val marka = secilenMarka
            if (marka != null && it != marka.ad) { secilenMarka = null; modeliSifirla() }
        }

        // Model seçildi
        actModel.onItemClickListener = AdapterView.OnItemClickListener { parent, _, pos, _ ->
            @Suppress("UNCHECKED_CAST")
            val secenek = parent.getItemAtPosition(pos) as Secenek<Model>
            val model = secenek.deger
            if (model == null) cbListedeYok.isChecked = true
            else viewLifecycleOwner.lifecycleScope.launch { modelSec(model) }
        }
        actModel.yaziDegisince {
            val model = secilenModel
            if (model != null && it != model.ad) { secilenModel = null; yiliSifirla() }
        }

        // Elle modda araç tipi değişince çekiş listesi ve motor hacmi birimi (litre / cc) değişir
        tgElleTip.addOnButtonCheckedListener { _, _, secili ->
            if (secili && cbListedeYok.isChecked) cekisListesiniKur(KatalogSecimi.genelCekisler(aktifTip()))
            if (secili && motorElle) motorElleAlanlari()
        }

        // Yakıt "Elektrik" seçilince motor hacmi sorulmaz
        actYakit.doAfterTextChanged { elektrikMi() }

        // Şanzıman değişince motor listesi o şanzımanda satılan motorlara göre yeniden kurulur
        tgSanziman.addOnButtonCheckedListener { _, _, _ ->
            if (programatik) return@addOnButtonCheckedListener
            sanzimanUyarisi(null)
            viewLifecycleOwner.lifecycleScope.launch { motorlariYukle() }
        }

        // Yıl: 4 hane yazılınca ya da listeden seçilince o yılın kasası aranır
        actYil.yaziDegisince { yazi ->
            secilenKasa = null; secilenYil = null
            motoruSifirla()
            val yil = yazi.toIntOrNull()
            if (yazi.length == 4 && yil != null) viewLifecycleOwner.lifecycleScope.launch { yilSec(yil) }
        }

        // Motor seçildi
        actMotor.onItemClickListener = AdapterView.OnItemClickListener { parent, _, pos, _ ->
            @Suppress("UNCHECKED_CAST")
            val secenek = parent.getItemAtPosition(pos) as Secenek<Motor>
            when (secenek.ozel) {
                OzelSecenek.LISTEDE_YOK -> motoruElleYaz()
                OzelSecenek.BILMIYORUM -> { secilenMotor = null; motorBilinmiyor = true }
                null -> { secilenMotor = secenek.deger; motorBilinmiyor = false }
                else -> {} // Başlık / geri satırları motor listesinde yok
            }
        }
        // "Ruhsatta kW mı yazıyor?": çevirici penceresi. Motor listesi varsa o güce yakın motorlar seçilebilir.
        kok.findViewById<TextView>(R.id.tvGucCevir).setOnClickListener {
            val liste = if (motorElle) emptyList() else motorlar
            GucCevirici.pencereGoster(requireContext(), liste) { motor -> motoruSec(motor) }
        }
        actMotor.yaziDegisince {
            val motor = secilenMotor
            if (motor != null && it != motorEtiketi(motor)) secilenMotor = null
            if (motorBilinmiyor && it != BILMIYORUM) motorBilinmiyor = false
        }

        // Paket seçildi ("Bilmiyorum" = paket yok)
        actPaket.onItemClickListener = AdapterView.OnItemClickListener { parent, _, pos, _ ->
            @Suppress("UNCHECKED_CAST")
            secilenPaket = (parent.getItemAtPosition(pos) as Secenek<Paket>).deger
        }
    }

    // Çevirici penceresinden seçilen motor: listeden seçilmiş gibi kutuya yazılır
    private fun motoruSec(motor: Motor) {
        secilenMotor = motor
        motorBilinmiyor = false
        programatikOlarak { actMotor.setText(motorEtiketi(motor), false) }
        til(R.id.tilMotor).error = null
    }

    // Kutunun yazısı kullanıcı tarafından değişince çalışır (kodun yazdıkları sayılmaz)
    private fun MaterialAutoCompleteTextView.yaziDegisince(islem: (String) -> Unit) {
        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                if (!programatik) islem(s?.toString()?.trim().orEmpty())
            }
        })
    }

    // Kodun kutulara yazdığı yazılar dinleyicileri tetiklemesin
    private inline fun programatikOlarak(islem: () -> Unit) {
        val onceki = programatik // İç içe çağrılırsa (örn. yakıt dinleyicisi) dıştaki blok bozulmasın
        programatik = true
        try { islem() } finally { programatik = onceki }
    }

    // =====================================================================
    // Modlar ve adım adım seçim
    // =====================================================================

    private fun katalogModunaGec() {
        tgElleTip.visibility = View.GONE
        secilenTip = null
        markaBasliklariniGoster(acik = false)
        modeliSifirla()
    }

    // Marka kutusu boşken "Otomobiller ›" / "Motosikletler ›" başlıkları görünür.
    // Kullanıcı başlığa dokunmadan yazarsa bütün markalarda aranır.
    private fun markaBasliklariniGoster(acik: Boolean) {
        listeKutusu(R.id.tilMarka, actMarka,
            AramaliListe(requireContext(), markalar, { it.ad }, LISTEDE_YOK,
                basliklar = listOf("Otomobiller  ›" to OzelSecenek.OTOMOBILLER, "Motosikletler  ›" to OzelSecenek.MOTOSIKLETLER)),
            "Marka (seçin ya da yazarak arayın)")
        secilenMarka = null
        programatikOlarak { actMarka.setText("", false) }
        if (acik) actMarka.post { actMarka.showDropDown() }
    }

    // Başlığa dokunuldu: sadece o tipin markaları, en üstte geri dönüş
    private suspend fun tipSec(tip: String, listeyiAc: Boolean = true) {
        secilenTip = tip
        val tipMarkalari = db.katalog().tipinMarkalari(tip)
        listeKutusu(R.id.tilMarka, actMarka,
            AramaliListe(requireContext(), tipMarkalari, { it.ad }, LISTEDE_YOK, geri = "‹  Tüm markalar"),
            if (tip == AracTipleri.MOTOSIKLET) "Motosiklet markası" else "Otomobil markası")
        secilenMarka = null
        programatikOlarak { actMarka.setText("", false) }
        modeliSifirla()
        if (listeyiAc) actMarka.post { actMarka.showDropDown() }
    }

    private fun elleModaGec() {
        // Tip başlıktan seçildiyse tekrar sorulmaz
        val tip = secilenTip
        if (tip != null) {
            tgElleTip.check(if (tip == AracTipleri.MOTOSIKLET) R.id.btnTipMotosiklet else R.id.btnTipOtomobil)
            tgElleTip.visibility = View.GONE
        } else {
            tgElleTip.visibility = View.VISIBLE
            if (tgElleTip.checkedButtonId == View.NO_ID) tgElleTip.check(R.id.btnTipOtomobil)
        }
        secilenMarka = null; secilenModel = null; kasalar = emptyList()
        yaziKutusu(R.id.tilMarka, actMarka, "Marka")
        yaziKutusu(R.id.tilModel, actModel, "Model")
        programatikOlarak { actMarka.setText(""); actModel.setText("") }
        yiliSifirla()
        cekisListesiniKur(KatalogSecimi.genelCekisler(aktifTip()))
    }

    private suspend fun markaSec(marka: Marka) {
        secilenMarka = marka
        modeliSifirla()
        // Tip başlıktan seçildiyse sadece o tipin modelleri (Honda + Motosikletler -> Civic çıkmaz)
        val tip = secilenTip
        val modeller = if (tip != null) db.katalog().tipinModelleri(marka.id, tip) else db.katalog().modeller(marka.id)
        listeKutusu(R.id.tilModel, actModel, AramaliListe(requireContext(), modeller, { it.ad }, LISTEDE_YOK),
            "Model (yazarak arayın)")
        actModel.requestFocus()
    }

    private suspend fun modelSec(model: Model) {
        secilenModel = model
        yiliSifirla()
        kasalar = db.katalog().kasalar(model.id)
        if (kasalar.isNotEmpty()) {
            // Katalogda kasa bilgisi var: sadece kasaların kapsadığı yıllar
            val yillar = KatalogSecimi.kasaYillari(kasalar)
            listeKutusu(R.id.tilYil, actYil, AramaliListe(requireContext(), yillar, { it.toString() }), "Üretim Yılı")
        }
        cekisListesiniKur(KatalogSecimi.genelCekisler(model.tip))
    }

    private suspend fun yilSec(yil: Int) {
        val model = secilenModel ?: return
        if (kasalar.isEmpty()) return
        val kasa = db.katalog().yilinKasasi(model.id, yil) ?: return
        secilenKasa = kasa
        secilenYil = yil

        motorlariYukle()

        // Paketler: varsa seçim kutusu görünür, en üstte "Bilmiyorum"
        paketler = db.katalog().paketler(kasa.id)
        secilenPaket = null
        til(R.id.tilPaket).visibility = if (paketler.isEmpty()) View.GONE else View.VISIBLE
        actPaket.setAdapter(AramaliListe(requireContext(), paketler, { it.ad }, bilmiyorum = BILMIYORUM))
        programatikOlarak { actPaket.setText("", false) }

        val cekisler = db.katalog().cekisler(kasa.id).map { it.ad }
        cekisListesiniKur(cekisler.ifEmpty { KatalogSecimi.genelCekisler(model.tip) })
    }

    // Motor listesini kasa + yıl + şanzıman tipine göre kurar.
    // Kasanın şanzıman bilgisi yoksa şanzımana bakılmadan kasanın bütün motorları listelenir.
    private suspend fun motorlariYukle() {
        val kasa = secilenKasa ?: return
        val yil = secilenYil ?: return
        val tip = secilenSanzimanTipi()
        val sanzimanBilgisiVar = db.katalog().sanzimanSayisi(kasa.id) > 0

        // Önceki motor seçimi geçersiz olabilir: sıfırla
        secilenMotor = null; motorBilinmiyor = false
        programatikOlarak { actMotor.setText("") }
        sanzimanUyarisi(null)

        if (sanzimanBilgisiVar && tip == null) {
            motorlar = emptyList(); motorElle = false
            motorListeAlanlari()
            listeKutusu(R.id.tilMotor, actMotor, AramaliListe(requireContext(), emptyList<Motor>(), { it.ad }), "Motor (önce şanzımanı seçin)")
            til(R.id.tilMotor).helperText = null
            return
        }

        motorlar = if (sanzimanBilgisiVar) db.katalog().sanzimanaUygunMotorlar(kasa.id, tip!!, yil)
                   else db.katalog().motorlar(kasa.id)

        if (motorlar.isEmpty()) {
            if (sanzimanBilgisiVar) {
                sanzimanUyarisi("$yil için ${SanzimanTipleri.etiket(tip).lowercase()} şanzımanlı sürüm bulunamadı. " +
                    "Şanzımanı kontrol edin ya da motoru elle yazın.")
            }
            motoruElleYaz()
            return
        }
        motorElle = false
        motorListeAlanlari()
        listeKutusu(R.id.tilMotor, actMotor,
            AramaliListe(requireContext(), motorlar, { motorEtiketi(it) }, MOTOR_LISTEDE_YOK, BILMIYORUM), "Motor")
        til(R.id.tilMotor).helperText = MOTOR_IPUCU
    }

    private fun secilenSanzimanTipi(): String? = when (tgSanziman.checkedButtonId) {
        R.id.btnOtomatik -> SanzimanTipleri.OTOMATIK
        R.id.btnManuel -> SanzimanTipleri.MANUEL
        else -> null
    }

    private fun sanzimanUyarisi(metin: String?) {
        val uyari = kok.findViewById<TextView>(R.id.tvSanzimanUyari)
        uyari.text = metin.orEmpty()
        uyari.visibility = if (metin == null) View.GONE else View.VISIBLE
    }

    private fun motoruElleYaz() {
        secilenMotor = null
        motorBilinmiyor = false
        motorElle = true
        programatikOlarak { actMotor.setText(""); actYakit.setText("", false) }
        motorElleAlanlari()
        actMotor.requestFocus()
    }

    // Motor katalog listesinden seçiliyor: yazı klavyesi, yakıt kutusu gizli
    private fun motorListeAlanlari() {
        actMotor.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS or
            InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        til(R.id.tilMotor).isEnabled = true
        til(R.id.tilYakit).visibility = View.GONE
    }

    // Motor elle yazılıyor: hacim (sayı klavyesi; otomobilde litre, motosiklette cc) + yakıt listesi
    private fun motorElleAlanlari() {
        val motosiklet = motorTipi() == AracTipleri.MOTOSIKLET
        yaziKutusu(R.id.tilMotor, actMotor, if (motosiklet) "Motor hacmi (cc), örn. 650" else "Motor hacmi (L), örn. 1.6")
        actMotor.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        actMotor.keyListener = DigitsKeyListener.getInstance("0123456789.,") // "1,6" de yazılabilsin
        til(R.id.tilYakit).visibility = View.VISIBLE
        actYakit.setAdapter(AramaliListe(requireContext(), yakitlar(), { it }))
        // Otomobilde "LPG" seçilip motosiklete geçildiyse eski seçim kalmasın
        if (actYakit.text.toString() !in yakitlar()) actYakit.setText("", false)
        elektrikMi()
    }

    // Elektrikli araçta motor hacmi yoktur: kutu kapanır ve boşaltılır
    private fun elektrikMi() {
        val elektrik = motorElle && actYakit.text.toString() == ELEKTRIK
        til(R.id.tilMotor).isEnabled = !elektrik
        if (elektrik) {
            programatikOlarak { actMotor.setText("") }
            til(R.id.tilMotor).error = null
        }
    }

    // Motor hacmi birimi aracın tipine göre: listede yoksa seçilen tip, katalogdaysa modelin tipi
    private fun motorTipi(): String =
        if (cbListedeYok.isChecked) aktifTip() else secilenModel?.tip ?: AracTipleri.OTOMOBIL

    private fun yakitlar() = if (motorTipi() == AracTipleri.MOTOSIKLET) MOTOSIKLET_YAKITLARI else YAKITLAR

    // Hacim + yakıttan kaydedilecek motor yazısı. Geçersizse (0.0, aralık dışı, yakıt seçilmedi) null.
    //   Otomobil: "1,6" + Dizel -> "1.6 Dizel"   Motosiklet: "650" + Benzin -> "650 cc Benzin   Elektrik -> "Elektrik"
    private fun elleMotorYazisi(hacimYazi: String): String? {
        val yakit = actYakit.text.toString()
        if (yakit !in yakitlar()) return null
        if (yakit == ELEKTRIK) return ELEKTRIK
        val hacim = hacimYazi.replace(',', '.').toDoubleOrNull() ?: return null
        return if (motorTipi() == AracTipleri.MOTOSIKLET) {
            val cc = hacim.roundToInt()
            if (cc in MOTOSIKLET_HACIM_CC) "$cc cc $yakit" else null
        } else {
            if (hacim in OTOMOBIL_HACIM_LT) "${String.format(Locale.US, "%.1f", hacim)} $yakit" else null
        }
    }

    // Kayıtlı elle motoru ("1.6 Dizel", "650 cc Benzin", "Elektrik") hacim ve yakıt kutularına böler.
    // Eski biçimde serbest yazılmışsa ("1.6 Multijet") kutular boş kalır, eski yazı ipucu olarak gösterilir.
    private fun elleMotoruDoldur(elleMotor: String?) {
        motorElleAlanlari()
        val parca = elleMotor?.let { ELLE_MOTOR_DESENI.find(it.trim()) }
        programatikOlarak {
            actMotor.setText(parca?.groupValues?.get(1).orEmpty())
            actYakit.setText(parca?.groupValues?.get(3).orEmpty(), false)
        }
        elektrikMi()
        til(R.id.tilMotor).helperText =
            if (parca == null && !elleMotor.isNullOrBlank()) "Eski kayıt: \"$elleMotor\" – hacmi ve yakıtı yeniden girin" else null
    }

    // ---------- Sıfırlama: bir seçim değişince ondan sonrakiler temizlenir ----------

    private fun modeliSifirla() {
        secilenModel = null
        if (!cbListedeYok.isChecked) {
            listeKutusu(R.id.tilModel, actModel, AramaliListe(requireContext(), emptyList<Model>(), { it.ad }),
                "Model (önce marka seçin)")
        }
        programatikOlarak { actModel.setText("") }
        yiliSifirla()
    }

    private fun yiliSifirla() {
        kasalar = emptyList()
        yaziKutusu(R.id.tilYil, actYil, "Üretim Yılı")
        programatikOlarak { actYil.setText("") }
        secilenKasa = null; secilenYil = null
        motoruSifirla()
    }

    private fun motoruSifirla() {
        motorlar = emptyList(); secilenMotor = null; motorElle = true; motorBilinmiyor = false
        programatikOlarak { actMotor.setText(""); actYakit.setText("", false) }
        motorElleAlanlari()
        til(R.id.tilMotor).helperText = null
        paketler = emptyList(); secilenPaket = null
        til(R.id.tilPaket).visibility = View.GONE
        programatikOlarak { actPaket.setText("", false) }
        val tip = if (cbListedeYok.isChecked) aktifTip() else secilenModel?.tip
        cekisListesiniKur(if (tip != null) KatalogSecimi.genelCekisler(tip) else emptyList())
    }

    private fun cekisListesiniKur(secenekler: List<String>) {
        cekisSecenekleri = secenekler
        actCekis.setAdapter(AramaliListe(requireContext(), secenekler, { it }))
        if (actCekis.text.toString() !in secenekler) programatikOlarak { actCekis.setText("", false) }
    }

    // ---------- Kutu türleri ----------

    // Açılır liste: sağda ok, yazdıkça daralır
    private fun <T> listeKutusu(tilId: Int, kutu: MaterialAutoCompleteTextView, liste: AramaliListe<T>, ipucu: String) {
        til(tilId).endIconMode = TextInputLayout.END_ICON_DROPDOWN_MENU
        kutu.setAdapter(liste)
        kutu.hint = ipucu
    }

    // Düz yazı kutusu: liste yok, ok yok
    private fun yaziKutusu(tilId: Int, kutu: MaterialAutoCompleteTextView, ipucu: String) {
        til(tilId).endIconMode = TextInputLayout.END_ICON_NONE
        kutu.setAdapter(AramaliListe(requireContext(), emptyList<String>(), { it }))
        kutu.hint = ipucu
    }

    private fun aktifTip(): String =
        if (tgElleTip.checkedButtonId == R.id.btnTipMotosiklet) AracTipleri.MOTOSIKLET else AracTipleri.OTOMOBIL

    // =====================================================================
    // Güncelleme ve ekran döndürme
    // =====================================================================

    private suspend fun aracBilgileriyleDoldur(id: Long) {
        val arac = db.araclar().kayit(id) ?: return
        val model = arac.modelId?.let { db.katalog().model(it) }
        val marka = model?.let { db.katalog().marka(it.markaId) }

        if (model == null || marka == null) {
            // Listede olmayan araç
            programatikOlarak { cbListedeYok.isChecked = true }
            elleModaGec()
            tgElleTip.check(if (arac.elleTip == AracTipleri.MOTOSIKLET) R.id.btnTipMotosiklet else R.id.btnTipOtomobil)
            programatikOlarak {
                actMarka.setText(arac.elleMarka.orEmpty())
                actModel.setText(arac.elleModel.orEmpty())
            }
        } else {
            katalogModunaGec()
            tipSec(model.tip, listeyiAc = false) // Marka listesi aracın tipine göre açılsın
            programatikOlarak { actMarka.setText(marka.ad, false) }
            markaSec(marka)
            programatikOlarak { actModel.setText(model.ad, false) }
            modelSec(model)
        }

        // Şanzıman yıldan önce işaretlenir: motor listesi ikisine göre kurulur
        programatikOlarak {
            when (arac.sanzimanTipi) {
                SanzimanTipleri.OTOMATIK -> tgSanziman.check(R.id.btnOtomatik)
                SanzimanTipleri.MANUEL -> tgSanziman.check(R.id.btnManuel)
            }
        }
        programatikOlarak { actYil.setText(arac.yil.toString(), false) }
        yilSec(arac.yil)

        val motor = motorlar.find { it.id == arac.motorId }
        when {
            motor != null -> {
                secilenMotor = motor
                programatikOlarak { actMotor.setText(motorEtiketi(motor), false) }
            }
            // Motor listesi var ama kullanıcı "Bilmiyorum" seçmişti
            motorlar.isNotEmpty() && arac.elleMotor == null -> {
                motorBilinmiyor = true
                programatikOlarak { actMotor.setText(BILMIYORUM, false) }
            }
            else -> {
                if (motorlar.isNotEmpty()) motoruElleYaz()
                elleMotoruDoldur(arac.elleMotor)
            }
        }
        val paket = paketler.find { it.id == arac.paketId }
        secilenPaket = paket
        if (paketler.isNotEmpty()) programatikOlarak { actPaket.setText(paket?.ad ?: BILMIYORUM, false) }
        programatikOlarak { actCekis.setText(arac.cekis, false) }
        etKm.setText(arac.km.toString())
    }

    // Ekran döndürülünce: yazılar sistem tarafından geri konur, biz sadece seçili nesneleri ve listeleri yükleriz
    private suspend fun secimleriGeriYukle(durum: Bundle) {
        val yil = actYil.text.toString().toIntOrNull()
        val motorYazisi = actMotor.text.toString()
        val yakitYazisi = actYakit.text.toString()
        val cekisYazisi = actCekis.text.toString()

        if (cbListedeYok.isChecked) {
            tgElleTip.visibility = View.VISIBLE
            yaziKutusu(R.id.tilMarka, actMarka, "Marka")
            yaziKutusu(R.id.tilModel, actModel, "Model")
            cekisListesiniKur(KatalogSecimi.genelCekisler(aktifTip()))
        } else {
            val marka = markalar.find { it.id == durum.getInt(K_MARKA, -1) }
            val model = durum.getInt(K_MODEL, -1).takeIf { it >= 0 }?.let { db.katalog().model(it) }
            // Marka listesini (başlıklar ya da seçilen tipin markaları) geri kur, kutudaki yazıyı koru
            val yaziMarka = actMarka.text.toString()
            val yaziModel = actModel.text.toString() // tipSec model kutusunu temizlediği için önceden alınır
            val tip = durum.getString(K_TIP)
            if (tip != null) tipSec(tip, listeyiAc = false) else markaBasliklariniGoster(acik = false)
            programatikOlarak { actMarka.setText(yaziMarka, false) }
            if (marka != null) {
                secilenMarka = marka
                markaSec(marka)
                programatikOlarak { actModel.setText(yaziModel, false) }
                if (model != null) modelSec(model)
            }
            if (yil != null) {
                programatikOlarak { actYil.setText(yil.toString(), false) }
                yilSec(yil)
            }
            if (!durum.getBoolean(K_ELLE_MOTOR, true)) {
                secilenMotor = motorlar.find { it.id == durum.getInt(K_MOTOR, -1) }
                motorBilinmiyor = durum.getBoolean(K_MOTOR_BILINMIYOR, false)
            } else if (motorlar.isNotEmpty()) {
                motoruElleYaz()
            }
            secilenPaket = paketler.find { it.id == durum.getInt(K_PAKET, -1) }
        }
        // Motor elle yazılıyorsa hacim/yakıt kutuları yeniden kurulur (görünürlük döndürmede korunmaz)
        if (motorElle) motorElleAlanlari()
        programatikOlarak {
            actMotor.setText(motorYazisi, false)
            if (motorElle) actYakit.setText(yakitYazisi, false)
            if (paketler.isNotEmpty()) actPaket.setText(secilenPaket?.ad ?: BILMIYORUM, false)
            if (cekisYazisi in cekisSecenekleri) actCekis.setText(cekisYazisi, false)
        }
        elektrikMi()
    }

    // =====================================================================
    // Kaydet
    // =====================================================================

    private fun kaydet() {
        if (kaydediliyor) return // Kayıt sürerken ikinci basış görmezden gelinir
        val listedeYok = cbListedeYok.isChecked
        val markaYazi = actMarka.text.toString().trim()
        val modelYazi = actModel.text.toString().trim()
        val yil = actYil.text.toString().toIntOrNull()
        val motorYazi = actMotor.text.toString().trim()
        val cekis = actCekis.text.toString().trim()
        val km = etKm.text.toString().noktasizSayi()

        var gecerli = true
        fun kontrol(tilId: Int, dogru: Boolean, hata: String) {
            til(tilId).error = if (dogru) null else hata
            if (!dogru) gecerli = false
        }

        if (listedeYok) {
            kontrol(R.id.tilMarka, markaYazi.isNotEmpty(), "Markayı yazın")
            kontrol(R.id.tilModel, modelYazi.isNotEmpty(), "Modeli yazın")
        } else {
            kontrol(R.id.tilMarka, secilenMarka != null, "Listeden seçin ya da \"Aracım listede yok\"u işaretleyin")
            kontrol(R.id.tilModel, secilenModel != null, "Listeden seçin ya da \"Aracım listede yok\"u işaretleyin")
        }
        val yilAraligi = KatalogSecimi.EN_ESKI_YIL..KatalogSecimi.EN_YENI_YIL
        val yilListede = kasalar.isEmpty() || (yil != null && yil in KatalogSecimi.kasaYillari(kasalar))
        kontrol(R.id.tilYil, yil != null && yil in yilAraligi && yilListede,
            if (kasalar.isNotEmpty()) "Listeden bir yıl seçin" else "${yilAraligi.first} ile ${yilAraligi.last} arası bir yıl girin")
        // Liste varsa listeden (ya da "Bilmiyorum") seçilmeli; liste yoksa hacim + yakıt elle girilmeli
        val elleMotor = if (motorElle && secilenMotor == null && !motorBilinmiyor) elleMotorYazisi(motorYazi) else null
        if (motorElle && secilenMotor == null && !motorBilinmiyor) {
            val yakit = actYakit.text.toString()
            kontrol(R.id.tilYakit, yakit in yakitlar(), "Yakıt seçin")
            if (yakit != ELEKTRIK) {
                kontrol(R.id.tilMotor, elleMotor != null,
                    if (motorTipi() == AracTipleri.MOTOSIKLET) "50 ile 3000 cc arası bir hacim yazın (örn. 650)"
                    else "0,6 ile 10,0 litre arası bir hacim yazın (örn. 1.6)")
            } else {
                til(R.id.tilMotor).error = null
            }
        } else {
            kontrol(R.id.tilMotor, secilenMotor != null || motorBilinmiyor,
                "Listeden seçin (emin değilseniz \"Bilmiyorum\")")
        }
        kontrol(R.id.tilCekis, cekis in cekisSecenekleri, "Çekiş seçin")
        val sanzimanTipi = secilenSanzimanTipi()
        if (sanzimanTipi == null) { sanzimanUyarisi("Şanzımanı seçin"); gecerli = false }
        kontrol(R.id.tilKm, km != null, "Km'yi yazın")
        if (!gecerli || yil == null || km == null) return

        val model = secilenModel
        val kayit = AracKaydi(
            id = guncellenenId ?: 0,
            modelId = if (listedeYok) null else model?.id,
            elleMarka = if (listedeYok) markaYazi else null,
            elleModel = if (listedeYok) modelYazi else null,
            elleTip = if (listedeYok) aktifTip() else null,
            yil = yil,
            km = km,
            kasaId = if (listedeYok) null else secilenKasa?.id,
            motorId = secilenMotor?.id,
            elleMotor = elleMotor, // "1.6 Dizel" / "650 cc Benzin" / "Elektrik"; motor_id ile ikisi de boş = "Bilmiyorum"
            paketId = secilenPaket?.id,
            cekis = cekis,
            sanzimanTipi = sanzimanTipi,
            kmTarihi = java.time.LocalDate.now() // Form kaydedilince km girilmiş / onaylanmış sayılır
        )

        klavyeyiKapat()
        val aktivite = requireActivity() as AnaAktivite
        // Kayıt başladı: buton kapanır, ikinci basışta aynı araç bir daha eklenmez
        val btnKaydet = kok.findViewById<MaterialButton>(R.id.btnKaydet)
        kaydediliyor = true
        btnKaydet.isEnabled = false
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                // Araç ve yaklaşan bakımları tek işlem (transaction): planlar yazılırken hata çıkarsa
                // araç da kaydedilmez; garajda bakımsız araç kalmaz, tekrar denemede çift araç oluşmaz.
                if (guncellemeModu) {
                    db.withTransaction {
                        val eski = db.araclar().kayit(kayit.id)
                        db.araclar().guncelle(kayit)
                        // Kasa ya da motor değiştiyse (örn. "Bilmiyorum" -> "320d") kitapçık bakımları yeniden hesaplanır
                        if (eski == null || eski.kasaId != kayit.kasaId || eski.motorId != kayit.motorId ||
                            eski.sanzimanTipi != kayit.sanzimanTipi || eski.yil != kayit.yil) {
                            BakimHesaplayici.aracinPlanlariniKur(db, kayit.id)
                        }
                    }
                    Toast.makeText(aktivite, "Araç güncellendi", Toast.LENGTH_SHORT).show()
                    // Kayıt sürerken uygulama arka plana alındıysa ekran geçişi geri dönünce yapılır (bkz. AnaAktivite)
                    viewLifecycleOwner.withStarted { parentFragmentManager.popBackStack() }
                } else {
                    db.withTransaction {
                        val yeniId = db.araclar().ekle(kayit)
                        BakimHesaplayici.aracinPlanlariniKur(db, yeniId) // Kitapçıktaki planlardan yaklaşan bakımlar
                    }
                    Toast.makeText(aktivite, "Araç kaydedildi", Toast.LENGTH_SHORT).show()
                    viewLifecycleOwner.withStarted { aktivite.anaEkraniDegistir(GarajEkrani()) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Kayıt başarısız: kullanıcıya söylenir, buton tekrar açılır
                Log.e("GearNote", "Araç kaydedilemedi", e)
                Toast.makeText(aktivite, "Araç kaydedilemedi, tekrar deneyin.", Toast.LENGTH_LONG).show()
                kaydediliyor = false
                btnKaydet.isEnabled = true
            }
        }
    }

    private fun klavyeyiKapat() {
        val imm = requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(kok.windowToken, 0)
    }
}
