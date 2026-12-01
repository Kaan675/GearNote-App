"""Ajanların grup JSON'larını doğrular ve katalog.json'a ekler.

Kullanım: python -I birlestir.py <katalog.json> <grup klasörü> [--yaz]
--yaz verilmezse sadece doğrular ve rapor verir (dosyaya dokunmaz).
"""
import json, sys, glob, os, re

TABLOLAR = ["kasalar", "motorlar", "sanzimanlar", "paketler", "cekisler", "bakimPlanlari"]
ALANLAR = {
    "kasalar": ["id", "model", "ad", "baslangic", "bitis", "gorsel", "fren", "bijon", "merkezDelik", "jant"],
    "motorlar": ["id", "kasa", "ad", "cc", "hp", "yakit", "yagLt", "yagTipi", "antifrizLt", "bataryaKwh"],
    "sanzimanlar": ["id", "kasa", "motor", "tip", "ad", "baslangic", "bitis", "yagTipi", "yagLt", "km", "ay"],
    "paketler": ["id", "kasa", "ad", "lastik", "basinc"],
    "cekisler": ["id", "kasa", "ad"],
    "bakimPlanlari": ["id", "kasa", "motor", "islem", "km", "ay"],
}
ZORUNLU = {"kasalar": ["id", "model", "ad", "baslangic"], "motorlar": ["id", "kasa", "ad", "yakit"],
           "sanzimanlar": ["id", "kasa", "tip", "ad"], "paketler": ["id", "kasa", "ad"],
           "cekisler": ["id", "kasa", "ad"], "bakimPlanlari": ["id", "kasa", "islem"]}
YAKITLAR = {"Benzin", "Dizel", "Hibrit", "Plug-in Hibrit", "Elektrik"}

katalog_yolu, klasor = sys.argv[1], sys.argv[2]
yaz = "--yaz" in sys.argv
metin = open(katalog_yolu, encoding="utf-8").read()
katalog = json.loads(metin)
model_idleri = {m[0] for marka in katalog["markalar"] for m in marka["modeller"]}

hatalar, uyarilar = [], []
gruplar = sorted(glob.glob(os.path.join(klasor, "grup*.json")))
yeni = {t: [] for t in TABLOLAR}
for dosya in gruplar:
    try:
        veri = json.load(open(dosya, encoding="utf-8"))
    except Exception as e:
        hatalar.append(f"{os.path.basename(dosya)}: JSON okunamadı: {e}"); continue
    for t in TABLOLAR:
        for s in veri.get(t, []):
            s["_dosya"] = os.path.basename(dosya)
            yeni[t].append(s)

# Grup dosyalarında olan kasalar katalogda varsa (BMW G20 gibi), eskileri çıkarılıp yenileri konur
yeni_kasa_idleri = {k["id"] for k in yeni["kasalar"]}
eski = {t: [s for s in katalog.get(t, []) if (s["id"] if t == "kasalar" else s["kasa"]) not in yeni_kasa_idleri]
        for t in TABLOLAR}

tum_kasalar = {k["id"]: k for k in eski["kasalar"] + yeni["kasalar"]}
tum_motorlar = {m["id"]: m for m in eski["motorlar"] + yeni["motorlar"]}

for t in TABLOLAR:
    goruldu = {}
    for s in eski[t] + yeni[t]:
        nerede = s.get("_dosya", "katalog")
        # Katalogda boş (null) alanlar yazılmaz; sadece zorunlu alanlar mutlaka olmalı
        eksik = [a for a in ZORUNLU[t] if a not in s]
        if eksik: hatalar.append(f"{nerede} {t} id={s.get('id')}: eksik alan {eksik}")
        bos = [a for a in ZORUNLU[t] if s.get(a) in (None, "")]
        if bos: hatalar.append(f"{nerede} {t} id={s.get('id')}: zorunlu alan boş {bos}")
        fazla = [a for a in s if a not in ALANLAR[t] and a != "_dosya"]
        if fazla: uyarilar.append(f"{nerede} {t} id={s.get('id')}: bilinmeyen alan {fazla} (yok sayılacak)")
        i = s.get("id")
        if i in goruldu: hatalar.append(f"{nerede} {t}: id {i} tekrar ediyor ({goruldu[i]})")
        goruldu[i] = nerede
        if t == "kasalar":
            if s["model"] not in model_idleri: hatalar.append(f"{nerede} kasa {i}: model {s['model']} katalogda yok")
            if i // 10 != s["model"]: hatalar.append(f"{nerede} kasa {i}: id kuralı (model×10+n) bozuk")
        else:
            if s["kasa"] not in tum_kasalar: hatalar.append(f"{nerede} {t} id={i}: kasa {s['kasa']} yok")
            if i // 100 != s["kasa"]: hatalar.append(f"{nerede} {t} id={i}: id kuralı (kasa×100+n) bozuk")
            m = s.get("motor")
            if t in ("sanzimanlar", "bakimPlanlari") and m is not None:
                if m not in tum_motorlar: hatalar.append(f"{nerede} {t} id={i}: motor {m} yok")
                elif tum_motorlar[m]["kasa"] != s["kasa"]: hatalar.append(f"{nerede} {t} id={i}: motor {m} başka kasanın")
        if t == "motorlar" and s.get("yakit") not in YAKITLAR:
            uyarilar.append(f"{nerede} motor {i}: yakıt '{s.get('yakit')}' standart değil")
        if t == "sanzimanlar" and s.get("tip") not in ("O", "M"):
            hatalar.append(f"{nerede} şanzıman {i}: tip '{s.get('tip')}' O/M değil")

# Her kasada en az bir motor, bir şanzıman, bir çekiş olmalı
for kid, k in tum_kasalar.items():
    for t in ("motorlar", "sanzimanlar", "cekisler"):
        if not any(s["kasa"] == kid for s in eski[t] + yeni[t]):
            uyarilar.append(f"kasa {kid} ({k['ad']}): hiç {t} yok")

print(f"Grup dosyası: {len(gruplar)}")
for t in TABLOLAR: print(f"  {t}: yeni {len(yeni[t])}, toplam {len(eski[t]) + len(yeni[t])}")
print(f"HATA: {len(hatalar)}"); [print("  -", h) for h in hatalar]
print(f"UYARI: {len(uyarilar)}"); [print("  -", u) for u in uyarilar[:60]]

if yaz:
    if hatalar: sys.exit("Hata var, katalog.json'a yazılmadı.")
    def satirlar(t):
        liste = sorted(eski[t] + yeni[t], key=lambda s: s["id"])
        zorunlu = {"id", "model", "kasa", "ad", "baslangic", "yakit", "tip", "islem"}
        return ",\n".join("    " + json.dumps({a: s.get(a) for a in ALANLAR[t] if a in zorunlu or s.get(a) is not None},
                                               ensure_ascii=False, separators=(",", ":")) for s in liste)
    bas = metin.index('  "kasalar": [')
    son = ",\n\n".join(f'  "{t}": [\n{satirlar(t)}\n  ]' for t in TABLOLAR)
    yeni_metin = metin[:bas] + son + "\n}\n"
    yeni_metin = re.sub(r'"surum": (\d+)', lambda m: f'"surum": {int(m.group(1)) + 1}', yeni_metin, count=1)
    json.loads(yeni_metin)  # geçerlilik kontrolü
    open(katalog_yolu, "w", encoding="utf-8", newline="\n").write(yeni_metin)
    print("katalog.json yazıldı, surum:", json.loads(yeni_metin)["surum"])
