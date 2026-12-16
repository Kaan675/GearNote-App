package com.Lumos.gearnote

import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.fragment.app.Fragment
import com.google.android.material.button.MaterialButton

// Kullanım anlatımı: uygulama ilk açıldığında bir kez gösterilir, sonra Ayarlar > "Nasıl kullanılır?" ile açılır.
// Tek ekran vardır; "İleri" deyince simge, başlık ve metin değişir.
class TanitimEkrani : Fragment(R.layout.ekran_tanitim) {

    private class Adim(val simge: Int, val baslik: String, val metin: String)

    private var sayfa = 0

    // Geri tuşu önce bir önceki adıma döner; ilk adımdayken kapalıdır, o zaman ekran kapanır
    private val oncekiAdim = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            sayfa--
            goster()
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        sayfa = savedInstanceState?.getInt(K_SAYFA) ?: 0
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, oncekiAdim)
        ayarlar(requireContext()).edit().putBoolean(K_GOSTERILDI, true).apply()

        view.findViewById<MaterialButton>(R.id.btnTanitimGec).setOnClickListener { kapat() }
        view.findViewById<MaterialButton>(R.id.btnTanitimIleri).setOnClickListener {
            if (sayfa == ADIMLAR.lastIndex) {
                kapat()
            } else {
                sayfa++
                goster()
            }
        }
        goster()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(K_SAYFA, sayfa)
    }

    private fun goster() {
        val view = view ?: return
        val adim = ADIMLAR[sayfa]
        val sonSayfa = sayfa == ADIMLAR.lastIndex
        oncekiAdim.isEnabled = sayfa > 0
        view.findViewById<TextView>(R.id.tvTanitimAdim).text = "Adım ${sayfa + 1} / ${ADIMLAR.size}"
        view.findViewById<ImageView>(R.id.imgTanitim).setImageResource(adim.simge)
        view.findViewById<TextView>(R.id.tvTanitimBaslik).text = adim.baslik
        view.findViewById<TextView>(R.id.tvTanitimMetin).text = adim.metin
        view.findViewById<MaterialButton>(R.id.btnTanitimIleri).text = if (sonSayfa) "Başla" else "İleri"
        view.findViewById<MaterialButton>(R.id.btnTanitimGec).visibility = if (sonSayfa) View.GONE else View.VISIBLE
    }

    // Anlatımın altında hangi ekran varsa ona dönülür (ilk açılışta ana ekran, sonra Ayarlar).
    // Ekran zaten kapanıyorsa ya da uygulama arkadaysa geçiş yapılmaz (Android hata verirdi).
    private fun kapat() {
        if (isAdded && !isRemoving && !parentFragmentManager.isStateSaved) parentFragmentManager.popBackStack()
    }

    companion object {
        private const val K_SAYFA = "sayfa"
        private const val K_GOSTERILDI = "tanitim_gosterildi"

        private fun ayarlar(context: Context) = context.getSharedPreferences("ayarlar", Context.MODE_PRIVATE)

        fun gosterildiMi(context: Context): Boolean = ayarlar(context).getBoolean(K_GOSTERILDI, false)

        private val ADIMLAR = listOf(
            Adim(R.drawable.otomobil, "Aracınızı ekleyin",
                "ARAÇ EKLE'ye dokunup marka, model ve yılı seçin, km'yi yazın. Aracınız listede yoksa bilgileri elle girebilirsiniz."),
            Adim(R.drawable.tanitim_zil, "Bakımları takip edin",
                "Sol üstteki menüden Yaklaşan Bakımlarım'ı açın. Bakımı yaptırınca karttaki düğmeye dokunun; " +
                    "sonraki tarih ve km yeniden hesaplanır. İzin verirseniz bakım yaklaşınca bildirim gelir."),
            Adim(R.drawable.kamera, "Parçalarınızı kaydedin",
                "Garajım'da aracınıza dokunun, Tüm Parçalar'dan Parça Ekle'yi açın. Parça numarası kutusundaki kamera, numarayı fotoğraftan okur."),
            Adim(R.drawable.tanitim_fis, "Masraf ve belgeleri saklayın",
                "Bakım ve parça eklerken tutarı yazın, fiş ya da faturanın fotoğrafını ekleyin. Harcamalarınız Masraflar'da toplanır. " +
                    "Kayıtlarınız telefonunuzda durur; Ayarlar'dan yedek alabilirsiniz.")
        )
    }
}
