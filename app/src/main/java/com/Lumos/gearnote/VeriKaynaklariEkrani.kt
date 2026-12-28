package com.Lumos.gearnote

import android.os.Bundle
import android.text.method.LinkMovementMethod
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.text.HtmlCompat
import androidx.fragment.app.Fragment

// Menü > Veri Kaynakları: katalogda kullanılan açık verilerin atıfları.
// CC BY 4.0 lisanslı veriler (VehiclesDB, ANKUSI) görünür atıf + bağlantı ister; bu ekran o şartı karşılar.
// Kataloğa yeni bir kaynaktan veri eklenirse buraya da eklenmeli.
class VeriKaynaklariEkrani : Fragment(R.layout.ekran_veri_kaynaklari) {

    private class Kaynak(val baslik: String, val adres: String, val lisans: String, val lisansAdresi: String,
                         val aciklama: String)

    private val kaynaklar = listOf(
        Kaynak(
            "Car Specification Dataset 1945-2020 (Jahaidul Islam, Kaggle)",
            "https://www.kaggle.com/datasets/jahaidulislam/car-specification-dataset-1945-2020",
            "CC0 1.0 (Kamu malı)", "https://creativecommons.org/publicdomain/zero/1.0/",
            "Kasa (nesil) yılları, motor hacmi ve gücü, yakıt tipi, şanzıman ve çekiş seçenekleri. " +
                "1950 sonrası nesiller alındı, aynı motorun tekrarları birleştirildi."
        ),
        Kaynak(
            "Vehicle data by VehiclesDB (vehiclesdb.com)",
            "https://vehiclesdb.com",
            "CC BY 4.0", "https://creativecommons.org/licenses/by/4.0/",
            "Hangi modellerin Avrupa'da satıldığını belirlemek için kullanıldı (en az 4 Avrupa ülkesinin " +
                "araç kayıtlarında görünen modeller kataloğa eklendi). VehiclesDB'nin kendi kaynakları aşağıda."
        ),
        Kaynak(
            "ANKUSI Wheels – Wheel Fitment Dataset",
            "https://ankusiwheels.com/wheel-fitment-dataset/",
            "CC BY 4.0", "https://creativecommons.org/licenses/by/4.0/",
            "Bijon düzeni, jant merkez deliği ve fabrika jant ölçüleri. Yıllara göre kasalara eşleştirilip özetlendi."
        )
    )

    // VehiclesDB'nin ATTRIBUTION.md dosyasındaki üst kaynak bildirimleri (lisansları gereği aynen)
    private val vehiclesDbKaynaklari = listOf(
        Triple("Argentine initial car registrations (DNRPA)", "https://datos.jus.gob.ar/dataset/inscripciones-iniciales-de-autos",
            "Contains DNRPA vehicle registration data (Ministerio de Justicia, Argentina) from datos.jus.gob.ar, licensed under Creative Commons Attribution 4.0."),
        Triple("BITRE Road Vehicles Australia", "https://data.gov.au/data/dataset/road-vehicles-australia-january-2025",
            "© Commonwealth of Australia 2025. Source: Bureau of Infrastructure and Transport Research Economics (BITRE), Road vehicles Australia, January 2025 (data.gov.au), licensed under Creative Commons Attribution 3.0 Australia (https://creativecommons.org/licenses/by/3.0/au/). VehiclesDB aggregated, normalised and reconciled these counts to its make/model records; this is not endorsed by BITRE or the Commonwealth."),
        Triple("Natural Resources Canada fuel consumption ratings", "https://open.canada.ca/data/en/dataset/98f1a129-f628-4ce4-b24d-6f16bf24dd64",
            "Contains information licensed under the Open Government Licence – Canada (Natural Resources Canada fuel consumption ratings)."),
        Triple("Strassenverkehrsamt Kanton Thurgau", "https://data.tg.ch/explore/dataset/djs-stv-7/",
            "Contains data from the Strassenverkehrsamt Kanton Thurgau — \"Fahrzeugbestand Kanton Thurgau am 01.01.2026\" (data.tg.ch, dataset djs-stv-7; originally from the Open Data stock of the Swiss Federal Roads Office ASTRA), licensed CC BY 4.0. One canton only; aggregated, presence-only."),
        Triple("KBA FZ10", "https://www.kba.de/DE/Statistik/Produktkatalog/produkte/Fahrzeuge/fz10/fz10_gentab.html",
            "Datenquelle: Kraftfahrt-Bundesamt (KBA), Neuzulassungen von Personenkraftwagen nach Marken und Modellreihen (FZ 10); dl-de/by-2-0. Data reconciled/normalized by VehiclesDB (changes marked per license)."),
        Triple("KBA FZ 2.2, FZ 2.8, FZ 4.8", "https://www.kba.de/DE/Statistik/Produktkatalog/produkte/Fahrzeuge/fz2_b_uebersicht.html",
            "Datenquelle: Kraftfahrt-Bundesamt (KBA), Bestand an Personenkraftwagen (FZ 2.2) und an Nutzfahrzeugen (FZ 2.8) nach Herstellern und Handelsnamen sowie Neuzulassungen von Lastkraftwagen nach Herstellern und Handelsnamen (FZ 4.8); dl-de/by-2-0. Data reconciled/normalized by VehiclesDB (changes marked per license)."),
        Triple("DGT MATRABA (İspanya)", "https://www.dgt.es/menusecundario/dgt-en-cifras/matraba-listados/matriculaciones-automoviles-mensual.html",
            "Contains data from the Dirección General de Tráfico (DGT) vehicle registration microdata, reused under Spain's public sector information reuse terms (Ley 37/2007; datos.gob.es)."),
        Triple("Traficom (Finlandiya)", "https://tieto.traficom.fi/en/datatraficom/open-data",
            "Contains Traficom's open vehicle register data (Finland), licensed under Creative Commons Attribution 4.0."),
        Triple("CSO TEM20 (İrlanda)", "https://data.cso.ie/table/TEM20",
            "Contains Central Statistics Office (Ireland) data (table TEM20), licensed under Creative Commons Attribution 4.0 (© Government of Ireland)."),
        Triple("data.gov.il (İsrail)", "https://data.gov.il/dataset/degem-rechev-wltp",
            "Israel: aggregate vehicle counts derived from the vehicle register datasets of the Ministry of Transport and Road Safety (משרד התחבורה והבטיחות בדרכים), published on data.gov.il (Israel National Digital Agency). These counts are published as facts, with credit to data.gov.il, under the data.gov.il Terms of Use (https://data.gov.il/he/terms-of-use); they are not relicensed under CC BY 4.0."),
        Triple("SNCA (Lüksemburg)", "https://data.public.lu/en/datasets/operations-delta-des-vehicules-au-luxembourg/",
            "Contains public data from the Luxembourg vehicle register (SNCA, CC0)."),
        Triple("JPJ / data.gov.my (Malezya)", "https://data.gov.my/data-catalogue/registration_transactions_car",
            "Contains JPJ vehicle registration data from data.gov.my (Government of Malaysia), licensed under Creative Commons Attribution 4.0."),
        Triple("RDW Open Data (Hollanda)", "https://opendata.rdw.nl/Voertuigen/Open-Data-RDW-Gekentekende_voertuigen/m9d7-ebf2",
            "Contains public data from the Dutch vehicle register (CC0)."),
        Triple("Statens vegvesen PKK (Norveç)", "https://dataut.vegvesen.no/dataset/periodisk-kjoretoy-kontroll",
            "Contains data from Statens vegvesen — Periodisk kjøretøykontroll, licensed CC BY 4.0. Licence asserted by the publisher's own catalogue record (dataut.vegvesen.no) and mirrored by data.norge.no; the GitHub distribution itself carries no LICENSE file."),
        Triple("NZTA Motor Vehicle Register (Yeni Zelanda)", "https://opendata-nzta.opendata.arcgis.com/datasets/NZTA::motor-vehicle-register/about",
            "Contains data from the New Zealand Motor Vehicle Register (Waka Kotahi NZ Transport Agency), licensed under Creative Commons Attribution 4.0."),
        Triple("DLT (Tayland)", "https://gdcatalog.dlt.go.th/dataset/59a045dc-3ec4-4908-b035-ba789101b7f5",
            "Contains Thai Department of Land Transport first-registration statistics (gdcatalog.dlt.go.th), published as government open data (\"Open Data Common\")."),
        Triple("MVS / data.gov.ua (Ukrayna)", "https://data.gov.ua/dataset/06779371-308f-42d7-895e-5a39833375f0",
            "Contains vehicle registration data from Ukraine's Ministry of Internal Affairs (data.gov.ua), licensed under Creative Commons Attribution."),
        Triple("DfT/DVLA VEH0120 (Birleşik Krallık)", "https://www.gov.uk/government/statistical-data-sets/vehicle-licensing-statistics-data-files",
            "Contains public sector information licensed under the Open Government Licence v3.0 (source: Department for Transport / DVLA, table VEH0120)."),
        Triple("US EPA/DOE fueleconomy.gov", "https://www.fueleconomy.gov/feg/download.shtml",
            "Contains US EPA/DOE fuel economy data (fueleconomy.gov), a US Government work in the public domain; DOE acknowledged as requested.")
    )

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val kutu = view.findViewById<LinearLayout>(R.id.llKaynaklar)

        kaynaklar.forEach { k ->
            yaziEkle(kutu, "<a href=\"${k.adres}\">${k.baslik}</a>", 17f, R.color.gn_yazi, ustBosluk = 16)
            yaziEkle(kutu, "Lisans: <a href=\"${k.lisansAdresi}\">${k.lisans}</a>", 14f, R.color.gn_yazi_soluk)
            yaziEkle(kutu, k.aciklama, 14f, R.color.gn_ipucu)
        }

        yaziEkle(kutu, "VehiclesDB'nin kaynakları", 17f, R.color.gn_yazi, ustBosluk = 24)
        yaziEkle(kutu, "VehiclesDB verisi şu resmi kaynaklardan derlenmiştir. Lisansları gereği bildirimleri aynen aşağıdadır. " +
            "Modifications: VehiclesDB normalizes, reconciles, and curates the raw records.", 14f, R.color.gn_ipucu)
        vehiclesDbKaynaklari.forEach { (ad, adres, bildirim) ->
            yaziEkle(kutu, "<a href=\"$adres\">$ad</a>", 14f, R.color.gn_yazi_soluk, ustBosluk = 10)
            yaziEkle(kutu, bildirim, 12f, R.color.gn_ipucu)
        }

        yaziEkle(kutu, "Diğer bilgiler", 17f, R.color.gn_yazi, ustBosluk = 24)
        yaziEkle(kutu, "Tam bilgili araçlardaki motor yağı, lastik ölçüsü/basıncı ve bakım aralıkları üretici kullanım " +
            "kılavuzları ve resmi sitelerden araştırıldı. Bulunamayan değerler boş bırakıldı, tahmin yapılmadı.",
            14f, R.color.gn_ipucu)

        // SQLCipher'ın BSD lisansı, bildirimin uygulamada aynen yer almasını ister
        yaziEkle(kutu, "Kullanılan yazılım", 17f, R.color.gn_yazi, ustBosluk = 24)
        yaziEkle(kutu, "<a href=\"https://www.zetetic.net/sqlcipher/\">SQLCipher</a> – telefondaki veritabanını şifreler",
            14f, R.color.gn_yazi_soluk)
        yaziEkle(kutu, SQLCIPHER_LISANSI, 12f, R.color.gn_ipucu)
    }

    private companion object {
        const val SQLCIPHER_LISANSI = "Copyright (c) 2008-2023, ZETETIC LLC<br>All rights reserved.<br><br>" +
            "Redistribution and use in source and binary forms, with or without modification, are permitted provided " +
            "that the following conditions are met:<br>" +
            "* Redistributions of source code must retain the above copyright notice, this list of conditions and the " +
            "following disclaimer.<br>" +
            "* Redistributions in binary form must reproduce the above copyright notice, this list of conditions and " +
            "the following disclaimer in the documentation and/or other materials provided with the distribution.<br>" +
            "* Neither the name of the ZETETIC LLC nor the names of its contributors may be used to endorse or promote " +
            "products derived from this software without specific prior written permission.<br><br>" +
            "THIS SOFTWARE IS PROVIDED BY ZETETIC LLC ''AS IS'' AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT " +
            "NOT LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE " +
            "DISCLAIMED. IN NO EVENT SHALL ZETETIC LLC BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, " +
            "EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR " +
            "SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF " +
            "LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN " +
            "ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE."
    }

    private fun yaziEkle(kutu: LinearLayout, html: String, boyut: Float, renk: Int, ustBosluk: Int = 2) {
        val yogunluk = resources.displayMetrics.density
        val yazi = TextView(requireContext()).apply {
            text = HtmlCompat.fromHtml(html, HtmlCompat.FROM_HTML_MODE_COMPACT)
            textSize = boyut
            setTextColor(requireContext().getColor(renk))
            setLinkTextColor(requireContext().getColor(R.color.gn_menu_secili_yazi))
            movementMethod = LinkMovementMethod.getInstance()
            setPadding(0, (ustBosluk * yogunluk).toInt(), 0, 0)
        }
        kutu.addView(yazi)
    }
}
