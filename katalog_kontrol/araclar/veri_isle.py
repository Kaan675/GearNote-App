"""Açık veri setlerinden katalog.json'u genişletir.

Kullanım:
  python -I veri_isle.py <katalog.json> <kaynak klasörü> <kontrol klasörü> [--yaz]

Kaynak klasöründe beklenen dosyalar:
  Car Dataset 1945-2020.csv/Car Dataset 1945-2020.csv   (Kaggle, Jahaidul Islam, CC0)
  vehicles (1).csv                                       (VehiclesDB, CC BY 4.0)
  ankusi-wheel-fitment.txt                               (ANKUSI Wheels, CC BY 4.0)

Kurallar:
  - Var olan id'ler (marka, model, kasa ...) DEĞİŞMEZ. Yeni kayıtlar boş id'lere eklenir.
  - Ajanların araştırdığı kasalar (katalogda zaten olan kasalar) korunur; aynı nesil veri setinden eklenmez.
  - Yeni model sadece katalogdaki markalara, Car Dataset'te 1950 sonrası nesli olan ve VehiclesDB'de
    Avrupa'da kayıtlı görünen otomobiller için eklenir.
  - Yağ miktarı/tipi, antifriz, lastik basıncı, bakım planı EKLENMEZ (bu veri setlerinde yok; tahmin yapılmaz).
  - ANKUSI'den kasaya bijon düzeni, merkez delik çapı ve fabrika jant ölçüleri eklenir.
--yaz verilmezse katalog.json'a dokunmaz, sadece kontrol tablolarını yazar.
"""
import csv, json, os, re, sys, unicodedata
from collections import Counter, defaultdict

KATALOG, KAYNAK, KONTROL = sys.argv[1], sys.argv[2], sys.argv[3]
YAZ = "--yaz" in sys.argv
EN_ESKI = 1950
VERI_SONU = 2020          # Car Dataset 2020'de bitiyor
EU = {"nl", "fi", "gb", "ch", "es", "no", "lu", "de", "ie"}

katalog_metni = open(KATALOG, encoding="utf-8").read()
katalog = json.loads(katalog_metni)
os.makedirs(KONTROL, exist_ok=True)


def oku(ad):
    return list(csv.DictReader(open(os.path.join(KAYNAK, ad), encoding="utf-8-sig")))


def ascii_(s):
    s = s.replace("ı", "i").replace("İ", "I")
    return unicodedata.normalize("NFKD", s).encode("ascii", "ignore").decode()


def anahtar(s):
    """Model adlarını karşılaştırmak için sadeleştirir: '3 Series' / '3 Serisi' -> '3 serisi', 'A-Class' -> 'a serisi'."""
    s = ascii_(s).lower().replace("'", "")
    s = re.sub(r"\[.*?\]", " ", s)
    s = re.sub(r"[-\s](class|klasse|series|serie)\b", " serisi", s)
    s = re.sub(r"\bamg\b", " ", s)
    s = re.sub(r"[^a-z0-9 ]", " ", s)
    return re.sub(r"\s+", " ", s).strip()


def sayi(x, tip=float):
    try:
        return tip(float(x))
    except (TypeError, ValueError):
        return None


# ------------------------------------------------------------------ katalog
markalar = {m["ad"]: m for m in katalog["markalar"]}
MARKA_ESLE = {"Citroen": "Citroën", "SEAT": "Seat", "VAZ (Lada)": "Lada", "SsangYong": "SsangYong (KGM)", "Tofas": "Tofaş"}
for m in markalar:
    MARKA_ESLE.setdefault(m, m)


def otomobil_modelleri(marka):
    out = []
    for satir in marka["modeller"]:
        tip = satir[2] if len(satir) > 2 else marka["tip"]
        if tip != "M":
            out.append(satir)
    return out


kat_model = {}   # (marka adı, anahtar) -> model id
for m in markalar.values():
    for satir in otomobil_modelleri(m):
        a = anahtar(satir[1])
        kat_model[(m["ad"], a)] = satir[0]
        kat_model.setdefault((m["ad"], a.replace(" serisi", "")), satir[0])

# Tofaş'ın kendi modelleri dışındakiler (Palio, Tempra ...) Fiat'ta var; veri setindeki Tofas satırlarından sadece bunlar alınır
TOFAS = {"sahin": "Şahin", "dogan": "Doğan", "kartal": "Kartal", "murat 124": "Murat 124", "murat 131": "Murat 131",
         "131": "Murat 131", "serce": "Serçe"}
SONEK = {"rs", "gti", "r", "amg", "st", "opc", "gt", "variant", "sportback", "coupe", "cabrio", "convertible", "sedan",
         "wagon", "avant", "touring", "m", "gtd", "gte", "hybrid", "plug in", "e"}


def model_bul(marka, model_adi, nesil_bas):
    """Veri setindeki (marka, model) -> katalogdaki model id (yoksa None)."""
    a = anahtar(model_adi)
    if marka == "Tofaş":
        a = TOFAS.get(a)
        if a is None:
            return None, "tofas-fiat"
        a = anahtar(a)
    if marka == "Fiat" and a == "tipo" and nesil_bas and nesil_bas >= 2015:
        a = "egea"   # Türkiye'de 2015 sonrası Tipo = Egea
    for deneme in (a, a.replace(" serisi", "")):
        if (marka, deneme) in kat_model:
            return kat_model[(marka, deneme)], None
    # Sondaki performans/kasa tipi eklerini at: 'Golf GTI' -> Golf, 'C-Class AMG' -> C Serisi
    parca = a.split()
    while len(parca) > 1 and parca[-1] in SONEK:
        parca = parca[:-1]
        for deneme in (" ".join(parca), " ".join(parca).replace(" serisi", "")):
            if (marka, deneme) in kat_model:
                return kat_model[(marka, deneme)], None
    if parca and parca[0] == "amg" and len(parca) > 1:
        return model_bul(marka, " ".join(parca[1:]), nesil_bas)
    return None, None


# ------------------------------------------------------------------ VehiclesDB (Avrupa'da var mı?)
vdb = defaultdict(set)
for v in oku("vehicles (1).csv"):
    if v["kind"] != "car":
        continue
    # En az 4 Avrupa ülkesinin kayıtlarında görünen modeller (sadece Japonya/ABD'ye özgü modeller elenir)
    if len(set(v["countries"].split("|")) & EU) < 4:
        continue
    mk = MARKA_ESLE.get(v["make_name"], v["make_name"])
    vdb[mk].add(anahtar(v["model_name"]))
    for al in filter(None, v["aliases"].split("|")):
        vdb[mk].add(anahtar(al))

# ------------------------------------------------------------------ Car Dataset
YAKIT = {"gasoline": "Benzin", "petrol": "Benzin", "gasoline, gas": "Benzin", "rotor": "Benzin",
         "diesel": "Dizel", "hybrid": "Hibrit", "gasoline, electric": "Hibrit", "diesel, hybrid": "Hibrit",
         "electric": "Elektrik"}
CEKIS = {"front wheel drive": "Önden Çekiş", "rear wheel drive": "Arkadan İtiş", "all wheel drive (awd)": "4x4",
         "four wheel drive (4wd)": "4x4", "full": "4x4", "constant all wheel drive": "4x4"}
SANZ_ATILAN = re.compile(r"\b(\d?MT|\d?AT|AMT|CVT|DSG|EDC|S tronic|S-tronic|PDK|Powershift|EAT\d?|DCT|e-CVT|"
                         r"4WD|AWD|4x4|4Motion|4MATIC|xDrive|quattro|Steptronic|Tiptronic|Powerglide|"
                         r"Turbo Hydra-Matic|Hydra-Matic|Overdrive|Synchromesh|Robot|Automatic|Manual)\b.*$", re.I)


def nesil_tabani(g):
    g = re.sub(r"\[[^\]]*\]", "", g)
    g = re.sub(r"\(\s*(redesign|restyling|facelift[^)]*)\s*\)", "", g, flags=re.I)
    return re.sub(r"\s+", " ", g).strip()


def nesil_no(g):
    m = re.search(r"(\d+)\s*generation", g)
    return int(m.group(1)) if m else None


def nesil_adi(adlar):
    """Birleşen nesil adlarından okunur bir ad: 'F30/F31/F34 (6. nesil)'."""
    sira = [a for a, _ in adlar.most_common()]
    no = next((nesil_no(a) for a in sira if nesil_no(a)), None)
    kodlu = [a for a in sira if not re.fullmatch(r"\d+\s*generation", a)]
    if kodlu:
        ad = re.sub(r"\(?\s*\d+\s*generation\s*\)?", "", kodlu[0]).strip(" ()")
        ad = re.sub(r"\s+", " ", ad)
        if not ad:
            return f"{no}. nesil" if no else kodlu[0]
        return f"{ad} ({no}. nesil)" if no else ad
    return f"{no}. nesil" if no else sira[0]


satirlar = []
for x in oku("Car Dataset 1945-2020.csv/Car Dataset 1945-2020.csv"):
    mk = MARKA_ESLE.get(x["Make"])
    bas = sayi(x["Year_from"], int)
    if mk is None or bas is None or bas < EN_ESKI:
        continue
    if markalar[mk]["tip"] == "M":
        continue
    satirlar.append(x)

# Hedef (katalog modeli ya da yeni model) -> nesil tabanı -> satırlar.
# Aynı katalog modeline giden farklı adlar (Golf, Golf GTI, Golf R) burada birleşir.
gruplar = defaultdict(lambda: defaultdict(list))
yeni_adlar = {}            # ("YENI", marka, anahtar) -> gösterilecek ad
eslesmeyen = []


def yeni_model_adi(mk, model_adi):
    if mk == "Tofaş":
        return TOFAS.get(anahtar(model_adi), model_adi)
    ad = model_adi
    if re.search(r"-(Class|klasse)$", ad):
        kok = re.sub(r"-(Class|klasse)$", "", ad)
        return f"{kok} Serisi" if len(kok) == 1 else kok
    if ad.endswith(" Series"):
        return ad[:-7] + " Serisi"
    return ad


for x in satirlar:
    mk = MARKA_ESLE[x["Make"]]
    mid, neden = model_bul(mk, x["Modle"], sayi(x["Year_from"], int))
    if mid:
        hedef = mid
    elif neden == "tofas-fiat":
        eslesmeyen.append((mk, x["Modle"], "Tofaş üretimi Fiat modeli; Fiat altında zaten var"))
        continue
    else:
        a = anahtar(TOFAS.get(anahtar(x["Modle"]), x["Modle"])) if mk == "Tofaş" else anahtar(x["Modle"])
        # Sondaki ekleri at (yeni modelde de 'Laguna RS' ayrı model olmasın)
        p = a.split()
        while len(p) > 1 and p[-1] in SONEK:
            p = p[:-1]
        a = " ".join(p)
        if not (a in vdb.get(mk, set()) or mk == "Tofaş"):
            eslesmeyen.append((mk, x["Modle"], "VehiclesDB'de Avrupa kaydı yok"))
            continue
        hedef = ("YENI", mk, a)
        if hedef not in yeni_adlar or anahtar(x["Modle"]) == a:
            yeni_adlar[hedef] = yeni_model_adi(mk, x["Modle"])
    gruplar[hedef][nesil_tabani(x["Generation"]) or "?"].append(x)


def neslleri_birlestir(nesiller):
    """Aynı neslin farklı adlarını (6 generation (F3x) / F30/F31/F34) ve içindeki küçük alt grupları birleştirir."""
    liste = []
    for ad, rows in nesiller.items():
        bas = min(sayi(r["Year_from"], int) for r in rows)
        bitisler = [sayi(r["Year_to"], int) for r in rows]
        bit = None if any(b is None for b in bitisler) else max(bitisler)
        liste.append({"adlar": Counter({ad: len(rows)}), "bas": bas, "bit": bit, "rows": list(rows)})
    liste.sort(key=lambda g: (g["bas"], -len(g["rows"])))
    degisti = True
    while degisti:
        degisti = False
        for i, a in enumerate(liste):
            for j, b in enumerate(liste):
                if i == j:
                    continue
                a_bit = a["bit"] or 9999
                b_bit = b["bit"] or 9999
                ayni_aralik = a["bas"] == b["bas"] and a["bit"] == b["bit"] and len(a["rows"]) >= len(b["rows"])
                ayni_bas = abs(a["bas"] - b["bas"]) <= 1 and len(a["rows"]) >= len(b["rows"])
                no_a = {nesil_no(n) for n in a["adlar"]} - {None}
                no_b = {nesil_no(n) for n in b["adlar"]} - {None}
                farkli_no = bool(no_a and no_b and not (no_a & no_b))
                icinde = b["bas"] >= a["bas"] and b_bit <= a_bit and (
                    len(b["rows"]) < 3 or not re.search(r"\d", " ".join(b["adlar"])))
                if ayni_aralik or (ayni_bas and not farkli_no) or \
                        (icinde and not farkli_no and len(a["rows"]) >= len(b["rows"])):
                    a["adlar"] += b["adlar"]
                    a["rows"] += b["rows"]
                    a["bas"] = min(a["bas"], b["bas"])
                    a["bit"] = None if (a["bit"] is None or b["bit"] is None) else max(a["bit"], b["bit"])
                    liste.pop(j)
                    degisti = True
                    break
            if degisti:
                break
    return liste


# ------------------------------------------------------------------ eşleştirme
var_kasalar = defaultdict(list)            # model id -> var olan kasalar (ajan verisi)
for k in katalog.get("kasalar", []):
    var_kasalar[k["model"]].append(k)

model_nesilleri = defaultdict(list)        # model id -> nesil grupları
yeni_modeller = defaultdict(dict)          # marka adı -> {anahtar: (gösterilecek ad, [nesiller])}
for hedef, nesiller in sorted(gruplar.items(), key=lambda t: str(t[0])):
    birlesik = neslleri_birlestir(nesiller)
    if isinstance(hedef, int):
        model_nesilleri[hedef].extend(birlesik)
    else:
        _, mk, a = hedef
        yeni_modeller[mk][a] = [yeni_adlar[hedef], birlesik]

def motor_gruplari(g):
    """Nesildeki satırları motorlara ayırır: hacim (0.1 L), güç ve yakıt aynıysa tek motor."""
    motorlar = defaultdict(list)
    for r in g["rows"]:
        yakit = YAKIT.get(r["engine_type"].strip().lower())
        cc = sayi(r["capacity_cm3"], int)
        hp = sayi(r["engine_hp"], int)
        if yakit is None and r["battery_capacity_KW_per_h"]:
            yakit = "Elektrik"
        if yakit is None or (cc is None and hp is None):
            continue
        litre = None if (yakit == "Elektrik" or cc is None) else round(cc / 1000, 1)
        motorlar[(litre, hp, yakit)].append(r)
    return motorlar


# Motoru hiç bilinmeyen nesiller kataloğa girmez
for mid in list(model_nesilleri):
    model_nesilleri[mid] = [g for g in model_nesilleri[mid] if motor_gruplari(g)]
for mk in yeni_modeller:
    for a in list(yeni_modeller[mk]):
        yeni_modeller[mk][a][1] = [g for g in yeni_modeller[mk][a][1] if motor_gruplari(g)]
        if not yeni_modeller[mk][a][1]:
            eslesmeyen.append((mk, yeni_modeller[mk][a][0], "veri setinde motor bilgisi yok"))
            del yeni_modeller[mk][a]

# Yeni modellere id ver: marka×1000 + (otomobil sıra boşluğu). İKİSİ markalarında otomobiller 1-99 arası.
model_ekle = []
for mk, d in yeni_modeller.items():
    m = markalar[mk]
    var = {s[0] for s in m["modeller"]}
    oto_max = max([s[0] % 1000 for s in otomobil_modelleri(m)] or [0])
    sinir = 99 if m["tip"] == "I" else 999
    sira = oto_max
    for a, (ad, nesiller) in sorted(d.items(), key=lambda t: -len(sum((g["rows"] for g in t[1][1]), []))):
        sira += 1
        while m["id"] * 1000 + sira in var:
            sira += 1
        if sira > sinir:
            eslesmeyen.append((mk, ad, "markada boş model id kalmadı"))
            continue
        mid = m["id"] * 1000 + sira
        satir = [mid, ad] + (["O"] if m["tip"] == "I" else [])
        m["modeller"].append(satir)
        model_ekle.append((mk, mid, ad))
        model_nesilleri[mid].extend(nesiller)

# ------------------------------------------------------------------ kasa / motor / şanzıman / çekiş üret
yeni = {t: [] for t in ("kasalar", "motorlar", "sanzimanlar", "cekisler")}
rapor_kasa = []
atlanan = []


def motor_adi(trim, rozetli):
    ad = SANZ_ATILAN.sub("", trim).strip()
    ad = re.sub(r"\s+", " ", ad)
    return ad


def sanziman_adi(tur, vites, yakit):
    v = f"{vites} ileri " if vites else ""
    t = tur.lower()
    if yakit == "Elektrik":
        return "O", "1 ileri sabit oranlı"
    if t == "manual":
        return "M", f"{v}manuel".capitalize() if not v else f"{v}manuel"
    if t == "automatic":
        return "O", f"{v}otomatik" if v else "Otomatik"
    if t == "robot" or "1 clutch" in t:
        return "O", f"{v}robotize" if v else "Robotize"
    if "2 clutch" in t:
        return "O", f"{v}çift kavramalı" if v else "Çift kavramalı"
    if "cvt" in t:
        return "O", "CVT"
    return None, None


for mid, nesiller in model_nesilleri.items():
    marka = next(m for m in markalar.values() if any(s[0] == mid for s in m["modeller"]))
    rozetli = marka.get("rozet", False)
    var = var_kasalar.get(mid, [])
    dolu = {k["id"] % 10 for k in var}
    nesiller = sorted(nesiller, key=lambda g: -g["bas"])
    # En yeni nesil 2015 sonrası başlamış ve veri setinin sonuna kadar sürüyorsa hâlâ üretiliyor sayılır
    if nesiller and nesiller[0]["bit"] and nesiller[0]["bit"] >= VERI_SONU - 1 and nesiller[0]["bas"] >= 2015:
        nesiller[0]["bit"] = None
    # Eski bir neslin bitişi bilinmiyorsa satırlardaki en geç yıl, o da yoksa sonraki neslin başlangıcı
    for i in range(1, len(nesiller)):
        g = nesiller[i]
        if g["bit"] is None:
            bilinen = [sayi(r["Year_to"], int) for r in g["rows"] if sayi(r["Year_to"], int)]
            g["bit"] = max(bilinen) if bilinen else max(g["bas"], nesiller[i - 1]["bas"])
    for g in nesiller:
        ad = nesil_adi(g["adlar"])
        cakisan = next((k for k in var if abs(k["baslangic"] - g["bas"]) <= 2), None)
        if cakisan:
            atlanan.append((mid, ad, g["bas"], f"ajan verisi korundu: kasa {cakisan['id']} {cakisan['ad']}"))
            continue
        bos = next((n for n in range(1, 10) if n not in dolu), None)
        if bos is None:
            atlanan.append((mid, ad, g["bas"], "modelde boş kasa id'si kalmadı (en fazla 9 kasa)"))
            continue
        dolu.add(bos)
        kid = mid * 10 + bos
        yeni["kasalar"].append({"id": kid, "model": mid, "ad": ad, "baslangic": g["bas"], "bitis": g["bit"],
                                "gorsel": None, "fren": None})
        motorlar = motor_gruplari(g)
        sirali = sorted(motorlar.items(), key=lambda t: -len(t[1]))
        if len(sirali) > 99:
            atlanan.append((mid, ad, g["bas"], f"{len(sirali) - 99} motor sığmadı (kasada en fazla 99)"))
            sirali = sirali[:99]
        sirali.sort(key=lambda t: (t[0][2], t[0][0] or 0, t[0][1] or 0))
        sanz_sira = 0
        for n, ((_, hp, yakit), rows) in enumerate(sirali, 1):
            moid = kid * 100 + n
            cc = Counter(sayi(r["capacity_cm3"], int) for r in rows).most_common(1)[0][0] if yakit != "Elektrik" else None
            adlar = Counter(motor_adi(r["Trim"], rozetli) for r in rows)
            mad = adlar.most_common(1)[0][0]
            if not mad or (not rozetli and not re.search(r"[A-Za-z]", mad) and cc):
                mad = f"{cc / 1000:.1f}" if cc else yakit
            batarya = next((sayi(r["battery_capacity_KW_per_h"]) for r in rows if sayi(r["battery_capacity_KW_per_h"])), None)
            yeni["motorlar"].append({"id": moid, "kasa": kid, "ad": mad, "cc": cc, "hp": hp, "yakit": yakit,
                                     "yagLt": None, "yagTipi": None, "antifrizLt": None,
                                     "bataryaKwh": batarya if yakit == "Elektrik" else None})
            sanz = defaultdict(list)
            for r in rows:
                tip, sad = sanziman_adi(r["transmission"], sayi(r["number_of_gears"], int), yakit)
                if tip:
                    sanz[(tip, sad)].append(r)
            for (tip, sad), srows in sorted(sanz.items()):
                if sanz_sira >= 99:
                    break
                sanz_sira += 1
                sb = min(sayi(r["Year_from"], int) for r in srows)
                bitler = [sayi(r["Year_to"], int) for r in srows]
                se = None if any(b is None for b in bitler) else max(bitler)
                yeni["sanzimanlar"].append({
                    "id": kid * 100 + sanz_sira, "kasa": kid, "motor": moid, "tip": tip, "ad": sad,
                    "baslangic": sb if sb > g["bas"] else None,
                    "bitis": se if (se is not None and g["bit"] is not None and se < g["bit"]) else None,
                    "yagTipi": None, "yagLt": None, "km": None, "ay": None})
        cekisler = sorted({CEKIS[r["drive_wheels"].strip().lower()] for r in g["rows"]
                           if r["drive_wheels"].strip().lower() in CEKIS},
                          key=["Önden Çekiş", "Arkadan İtiş", "4x4"].index)
        for n, c in enumerate(cekisler, 1):
            yeni["cekisler"].append({"id": kid * 100 + n, "kasa": kid, "ad": c})
        rapor_kasa.append((marka["ad"], mid, kid, ad, g["bas"], g["bit"], len(sirali), len(g["rows"]),
                           ", ".join(sorted(g["adlar"]))))

# ------------------------------------------------------------------ ANKUSI: bijon / merkez delik / jant
model_ad = {s[0]: (m["ad"], s[1]) for m in markalar.values() for s in m["modeller"]}
ank = defaultdict(list)   # model id -> satırlar
ank_eslesmeyen = Counter()
for a in oku("ankusi-wheel-fitment.txt"):
    mk = MARKA_ESLE.get(a["make"])
    yil = sayi(a["year"], int)
    if mk is None or yil is None:
        continue
    ad = re.sub(r"\[.*?\]", "", a["model"])
    ad = re.sub("^" + re.escape(a["make"]) + r"\s+", "", ad.strip(), flags=re.I)
    k = anahtar(ad)
    bulunan = None
    adaylar = sorted(((kk, mid) for (mm, kk), mid in kat_model.items() if mm == mk), key=lambda t: -len(t[0]))
    for kk, mid in adaylar:
        if k == kk or k.startswith(kk + " "):
            bulunan = mid
            break
    if bulunan:
        ank[bulunan].append((yil, a))
    else:
        ank_eslesmeyen[(mk, a["model"])] += 1

tum_kasalar = katalog.get("kasalar", []) + yeni["kasalar"]
model_kasalari = defaultdict(list)
for k in tum_kasalar:
    model_kasalari[k["model"]].append(k)


def yilin_kasasi(model, yil):
    """Uygulamadaki gibi: o yılı kapsayan kasalardan en yeni başlayanı."""
    aday = [k for k in model_kasalari[model] if k["baslangic"] <= yil <= (k["bitis"] or 2026)]
    return max(aday, key=lambda k: k["baslangic"])["id"] if aday else None


def jant_yazisi(j):
    j = re.sub(r"\s*F/R$", "", j.strip())
    j = re.sub(r"^F/R:\s*", "", j)
    j = re.sub(r"\s*at\s*(ET-?[\d.]+)\s*offset.*$", r" \1", j)
    m = re.fullmatch(r"F:\s*(\S+)\s*R:\s*(\S+)", j)
    return f"ön {m.group(1)} · arka {m.group(2)}" if m else j


rapor_jant = []
for k in tum_kasalar:
    rows = [a for (y, a) in ank.get(k["model"], []) if yilin_kasasi(k["model"], y) == k["id"]]
    if not rows:
        k["bijon"] = k["merkezDelik"] = k["jant"] = None
        continue
    bij = Counter(a["bolt_pattern"] for a in rows if a["bolt_pattern"])
    mer = Counter(a["center_bore_mm"] for a in rows if a["center_bore_mm"])
    jant = Counter(jant_yazisi(a["oe_wheel"]) for a in rows if a["oe_wheel"])
    k["bijon"] = " / ".join(b for b, _ in bij.most_common(2)) or None
    k["merkezDelik"] = sayi(mer.most_common(1)[0][0]) if mer else None
    k["jant"] = ", ".join(j for j, _ in jant.most_common(3)) or None
    rapor_jant.append((model_ad[k["model"]][0], model_ad[k["model"]][1], k["id"], k["ad"], k["bijon"],
                       k["merkezDelik"], k["jant"], len(rows)))

# ------------------------------------------------------------------ kontrol tabloları
def tablo(dosya, baslik, satirlar_):
    with open(os.path.join(KONTROL, dosya), "w", encoding="utf-8", newline="") as f:
        w = csv.writer(f, delimiter=";")
        w.writerow(baslik)
        w.writerows(satirlar_)


tablo("veriseti_yeni_modeller.csv", ["Marka", "Model id", "Model"], model_ekle)
tablo("veriseti_kasalar.csv", ["Marka", "Model id", "Kasa id", "Kasa", "Başlangıç", "Bitiş", "Motor sayısı",
                               "Veri seti satırı", "Veri setindeki nesil adları"], rapor_kasa)
tablo("veriseti_atlananlar.csv", ["Model id", "Nesil", "Başlangıç", "Neden"], atlanan)
tablo("veriseti_eslesmeyen_modeller.csv", ["Marka", "Veri setindeki model", "Neden"], sorted(set(eslesmeyen)))
tablo("ankusi_jantlar.csv", ["Marka", "Model", "Kasa id", "Kasa", "Bijon", "Merkez delik (mm)", "Fabrika jantı",
                             "ANKUSI satırı"], rapor_jant)
tablo("ankusi_eslesmeyen.csv", ["Marka", "ANKUSI model", "Satır"],
      [(a, b, c) for (a, b), c in ank_eslesmeyen.most_common()])

print(f"yeni model: {len(model_ekle)}")
for t, l in yeni.items():
    print(f"yeni {t}: {len(l)}")
print(f"atlanan nesil: {len(atlanan)}, eşleşmeyen model: {len(set(eslesmeyen))}")
print(f"jant bilgisi olan kasa: {len(rapor_jant)} / {len(tum_kasalar)}")

# ------------------------------------------------------------------ katalog.json yaz
if YAZ:
    ALANLAR = {
        "kasalar": ["id", "model", "ad", "baslangic", "bitis", "gorsel", "fren", "bijon", "merkezDelik", "jant"],
        "motorlar": ["id", "kasa", "ad", "cc", "hp", "yakit", "yagLt", "yagTipi", "antifrizLt", "bataryaKwh"],
        "sanzimanlar": ["id", "kasa", "motor", "tip", "ad", "baslangic", "bitis", "yagTipi", "yagLt", "km", "ay"],
        "paketler": ["id", "kasa", "ad", "lastik", "basinc"],
        "cekisler": ["id", "kasa", "ad"],
        "bakimPlanlari": ["id", "kasa", "motor", "islem", "km", "ay"],
    }
    for t in ALANLAR:
        katalog[t] = sorted(katalog.get(t, []) + yeni.get(t, []), key=lambda s: s["id"]) if t != "kasalar" \
            else sorted(tum_kasalar, key=lambda s: s["id"])
    bas = katalog_metni.index('  "markalar": [')
    bolum = ["  \"markalar\": [\n" + ",\n".join(
        "    " + json.dumps({k: v for k, v in m.items() if k != "modeller"}, ensure_ascii=False)[:-1]
        + ', "modeller": ' + json.dumps(m["modeller"], ensure_ascii=False, separators=(",", ":")) + "}"
        for m in sorted(katalog["markalar"], key=lambda m: m["id"])) + "\n  ]"]
    for t, alanlar in ALANLAR.items():
        # Boş (null) isteğe bağlı alanlar yazılmaz; uygulama olmayan alanı null sayar (dosya küçülür)
        zorunlu = {"id", "model", "kasa", "ad", "baslangic", "yakit", "tip", "islem"}
        bolum.append(f'  "{t}": [\n' + ",\n".join(
            "    " + json.dumps({a: s.get(a) for a in alanlar if a in zorunlu or s.get(a) is not None},
                                ensure_ascii=False, separators=(",", ":"))
            for s in katalog[t]) + "\n  ]")
    metin = katalog_metni[:bas] + ",\n\n".join(bolum) + "\n}\n"
    metin = re.sub(r'"surum": (\d+)', lambda m: f'"surum": {int(m.group(1)) + 1}', metin, count=1)
    json.loads(metin)
    open(KATALOG, "w", encoding="utf-8", newline="\n").write(metin)
    print("katalog.json yazıldı:", os.path.getsize(KATALOG) // 1024, "KB, surum", json.loads(metin)["surum"])
