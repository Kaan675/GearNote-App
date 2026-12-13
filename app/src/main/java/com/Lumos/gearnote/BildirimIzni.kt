package com.Lumos.gearnote

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder

// Bildirim iznini ister (Android 13+). Kamera izninde olduğu gibi reddedilirse uygulama çökmez:
//  - Bir kez reddedildiyse kısa bir mesaj
//  - "Bir daha sorma" dendiyse (Android artık izin penceresini göstermez) "Ayarları Aç" düğmeli pencere
// Fragment'ın alanı olarak oluşturulmalı (registerForActivityResult ekran açılmadan kaydedilmek zorunda):
//   private val bildirimIzni = BildirimIzni(this) { verildi -> ... }
class BildirimIzni(private val fragment: Fragment, private val sonuc: (Boolean) -> Unit) {

    private val izinIste = fragment.registerForActivityResult(ActivityResultContracts.RequestPermission()) { verildi ->
        if (!verildi) reddedildi()
        sonuc(verildi)
    }

    fun iste() {
        val context = fragment.context ?: return
        when {
            BakimHatirlatici.izinVar(context) -> sonuc(true)
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> izinIste.launch(Manifest.permission.POST_NOTIFICATIONS)
            // Android 12 ve öncesi izin sormaz; bildirimler telefon ayarlarından kapatılmıştır
            else -> { ayarlarPenceresi(); sonuc(false) }
        }
    }

    private fun reddedildi() {
        val context = fragment.context ?: return
        val kaliciRed = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !fragment.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)
        if (kaliciRed) ayarlarPenceresi()
        else Toast.makeText(context, "Bildirim izni verilmedi. Hatırlatmaları Ayarlar > Bildirimler'den açabilirsiniz.",
            Toast.LENGTH_LONG).show()
    }

    private fun ayarlarPenceresi() {
        val context = fragment.context ?: return
        MaterialAlertDialogBuilder(context, R.style.GearNote_Pencere)
            .setBackground(ContextCompat.getDrawable(context, R.drawable.pencere))
            .setTitle("Bildirimler kapalı")
            .setMessage("Bakım hatırlatmaları için GearNote'un bildirimlerini telefonun ayarlarından açabilirsiniz.")
            .setNegativeButton("Vazgeç", null)
            .setPositiveButton("Ayarları Aç") { _, _ ->
                val niyet = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                try {
                    fragment.startActivity(niyet)
                } catch (e: ActivityNotFoundException) {
                    Toast.makeText(context, "Ayarlar açılamadı", Toast.LENGTH_SHORT).show()
                }
            }
            .show()
    }
}
