"""Araştırılan bakım aralıklarını katalog.json'daki kasalara bakım planı olarak ekler.

Kullanım:
  python -I bakim_uygula.py <katalog.json> <kurallar klasörü> <kontrol klasörü> [--yaz]

Kurallar klasöründe:
  kurallar_*.json  marka bazında kurallar  {"marka","yakit","baslangic","bitis","motorAilesi","islem","km","ay","kaynak","guven"}
  kilavuz_*.json   kasa bazında kurallar   {"kasa","yakit","motorAilesi","islem","km","ay","kaynak","guven"}

Kurallar (kullanıcıyla kararlaştırılan "A" yolu):
  - Marka kuralı "Yüksek" güvenliyse (resmi Türkiye kaynağı) markanın o yıllardaki o yakıttaki bütün kasalarına uygulanır.
  - Marka kuralı "Orta" ise SADECE kaynağın ait olduğu modele (KAYNAK_MODEL tablosu) uygulanır; genelleme yapılmaz.
  - Kasa kuralları (kılavuz) doğrudan o kasaya uygulanır.
  - Plug-in hibrit satırları marka kurallarından alınmaz (benzinli değerlerden kopyalanmıştı).
  - Ajanların araştırdığı, zaten bakım planı olan kasalara dokunulmaz.
  - Kasanın başlangıç yılı kuralın yıl aralığında olmalı (bir önceki nesle taşmasın).
"""
import csv, glob, json, os, re, sys
from collections import defaultdict

KATALOG, KURAL, KONTROL = sys.argv[1], sys.argv[2], sys.argv[3]
YAZ = "--yaz" in sys.argv

# "Orta" güvenli marka kuralının kaynağı hangi modele ait? (adres parçası -> marka, model, yıl aralığı)
KAYNAK_MODEL = [
    ("renault-clio-iv-2012-2019", "Renault", "Clio", 2012, 2019),
    ("toyota-yaris", "Toyota", "Yaris", None, None),
    ("hyundai-tucson", "Hyundai", "Tucson", None, None),
    ("CV1/2024", "Kia", "EV6", 2021, None),
    ("nissan-qashqai", "Nissan", "Qashqai", None, None),
    ("ford-kuga-2013-2020", "Ford", "Kuga", 2013, 2020),
    ("volkswagen-t-roc-2018-2025", "Volkswagen", "T-Roc", 2017, None),
    ("seat-leon-iv-2020-2025", "Seat", "Leon", 2020, None),
    ("audi-q3-2018-2025", "Audi", "Q3", 2018, None),
    ("bmw-x2-2018-2023", "BMW", "X2", 2018, 2023),
    ("mercedes-benz-c-class-2000-2007", "Mercedes-Benz", "C Serisi", 2000, 2007),
    ("opel-astra-k-2016-2022", "Opel", "Astra", 2015, 2022),
    ("peugeot-308-2013-2021", "Peugeot", "308", 2013, 2021),
    ("citroen-c4-spacetourer-2018-2025", "Citroën", "C4 Spacetourer", 2018, None),
    ("Dacia-Duster", "Dacia", "Duster", 2017, None),
    ("dacia-duster", "Dacia", "Duster", None, None),
    ("toyota-corolla-hybrid", "Toyota", "Corolla", 2019, None),
    ("Peugeot-3008", "Peugeot", "3008", 2016, None),
    ("skoda-octavia-iv-2020-2025", "Skoda", "Octavia", 2020, None),
]

katalog_metni = open(KATALOG, encoding="utf-8").read()
k = json.loads(katalog_metni)
model_bilgi = {}
for m in k["markalar"]:
    for s in m["modeller"]:
        model_bilgi[s[0]] = (m["ad"], s[1])
planli = {p["kasa"] for p in k["bakimPlanlari"]}
motorlar = defaultdict(list)
for mo in k["motorlar"]:
    motorlar[mo["kasa"]].append(mo)
kasalar = {x["id"]: x for x in k["kasalar"]}

marka_kurallari, kasa_kurallari = [], []
for f in sorted(glob.glob(os.path.join(KURAL, "kurallar_*.json"))):
    marka_kurallari += json.load(open(f, encoding="utf-8"))["kurallar"]
for f in sorted(glob.glob(os.path.join(KURAL, "kilavuz_*.json"))):
    kasa_kurallari += json.load(open(f, encoding="utf-8"))["kurallar"]

degerli = lambda r: (r.get("km") or r.get("ay")) and r.get("guven") in ("Yüksek", "Orta")
atlanan = []


def kapsiyor(kasa, bas, bit):
    """Kasanın başlangıç yılı kuralın yıl aralığında mı (1 yıl tolerans)?"""
    b = kasa["baslangic"]
    return (bas is None or b >= bas - 1) and (bit is None or b < bit)


# kasa id -> [(kural, kaynak türü)]
hedef = defaultdict(list)
for r in filter(degerli, marka_kurallari):
    if r["yakit"] == "Plug-in Hibrit":
        atlanan.append((r["marka"], r["islem"], r["kaynak"], "plug-in hibrit değeri benzinliden kopyalanmış"))
        continue
    if r["guven"] == "Yüksek":
        for kid, ks in kasalar.items():
            if model_bilgi[ks["model"]][0] == r["marka"] and kapsiyor(ks, r["baslangic"], r["bitis"]):
                hedef[kid].append(r)
        continue
    esl = next((t for t in KAYNAK_MODEL if t[0] in r["kaynak"]), None)
    if esl is None:
        atlanan.append((r["marka"], r["islem"], r["kaynak"], "Orta güvenli ve kaynağın modeli belirsiz (genellenmedi)"))
        continue
    _, mk, model, ybas, ybit = esl
    bas = ybas if ybas is not None else r["baslangic"]
    bit = ybit if ybit is not None else r["bitis"]
    bulundu = False
    for kid, ks in kasalar.items():
        if model_bilgi[ks["model"]] == (mk, model) and kapsiyor(ks, bas, bit):
            hedef[kid].append(r)
            bulundu = True
    if not bulundu:
        atlanan.append((r["marka"], r["islem"], r["kaynak"], f"{mk} {model} için {bas}-{bit or ''} kasası katalogda yok"))
for r in filter(degerli, kasa_kurallari):
    if r["kasa"] in kasalar:
        hedef[r["kasa"]].append(r)
    else:
        atlanan.append((r.get("model"), r["islem"], r["kaynak"], f"kasa {r['kasa']} katalogda yok"))

# ------------------------------------------------------------------ plan satırları
yeni, rapor = [], []
for kid, kurallar in sorted(hedef.items()):
    if kid in planli:
        atlanan.append((kid, "-", "-", "kasada ajan araştırması planı var, dokunulmadı"))
        continue
    ks = kasalar[kid]
    mlist = motorlar[kid]
    # Kasa kuralı marka kuralından önceliklidir (aynı kalem + aynı motor için)
    kurallar = sorted(kurallar, key=lambda r: 0 if "kasa" in r else 1)
    atama = defaultdict(dict)  # islem -> motor id -> (km, ay, kural)
    for r in kurallar:
        uyan = [m for m in mlist if (r.get("yakit") is None or m["yakit"] == r["yakit"])
                and (not r.get("motorAilesi") or r["motorAilesi"].lower() in m["ad"].lower())]
        if not uyan:
            atlanan.append((kid, r["islem"], r["kaynak"], f"kasada {r['yakit']} {r.get('motorAilesi') or ''} motor yok"))
            continue
        for m in uyan:
            atama[r["islem"]].setdefault(m["id"], (r["km"], r["ay"], r))
    n = 0
    for islem, mot in atama.items():
        degerler = {(v[0], v[1]) for v in mot.values()}
        if len(mot) == len(mlist) and len(degerler) == 1:
            satirlar = [(None, next(iter(mot.values())))]       # bütün motorlar için tek satır
        else:
            satirlar = sorted(mot.items())
        for motor_id, (km, ay, r) in satirlar:
            n += 1
            if n > 99:
                atlanan.append((kid, islem, r["kaynak"], "kasada 99 plan sınırı aşıldı"))
                break
            yeni.append({"id": kid * 100 + n, "kasa": kid, "motor": motor_id, "islem": islem, "km": km, "ay": ay})
            mk, model = model_bilgi[ks["model"]]
            rapor.append((mk, model, kid, ks["ad"], islem, motor_id or "bütün motorlar", km, ay, r["guven"], r["kaynak"]))

os.makedirs(KONTROL, exist_ok=True)
with open(os.path.join(KONTROL, "bakim_planlari.csv"), "w", encoding="utf-8", newline="") as f:
    w = csv.writer(f, delimiter=";")
    w.writerow(["Marka", "Model", "Kasa id", "Kasa", "Kalem", "Motor", "km", "ay", "Güven", "Kaynak"])
    w.writerows(rapor)
with open(os.path.join(KONTROL, "bakim_atlananlar.csv"), "w", encoding="utf-8", newline="") as f:
    w = csv.writer(f, delimiter=";")
    w.writerow(["Marka/kasa", "Kalem", "Kaynak", "Neden"])
    w.writerows(atlanan)

kasa_say = len({p["kasa"] for p in yeni})
print(f"yeni plan satırı: {len(yeni)}, plan alan kasa: {kasa_say}, atlanan: {len(atlanan)}")

if YAZ:
    tum = sorted(k["bakimPlanlari"] + yeni, key=lambda p: p["id"])
    zorunlu = {"id", "kasa", "islem"}
    govde = ",\n".join("    " + json.dumps({a: p.get(a) for a in ["id", "kasa", "motor", "islem", "km", "ay"]
                                            if a in zorunlu or p.get(a) is not None},
                                           ensure_ascii=False, separators=(",", ":")) for p in tum)
    bas = katalog_metni.index('  "bakimPlanlari": [')
    son = katalog_metni.index("\n  ]", bas)
    metin = katalog_metni[:bas] + '  "bakimPlanlari": [\n' + govde + katalog_metni[son:]
    metin = re.sub(r'"surum": (\d+)', lambda m: f'"surum": {int(m.group(1)) + 1}', metin, count=1)
    json.loads(metin)
    open(KATALOG, "w", encoding="utf-8", newline="\n").write(metin)
    print("katalog.json yazıldı, surum", json.loads(metin)["surum"])
