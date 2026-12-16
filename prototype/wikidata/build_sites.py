"""Wikidata から世界遺産の一覧を取り出し、アプリ用の JSON を作る（Phase 3 の技術検証）。

使い方:
    python3 prototype/wikidata/build_sites.py            # Wikidata に問い合わせる
    python3 prototype/wikidata/build_sites.py raw.json   # 保存した結果から作り直す

出力: prototype/data/world-heritage-sites.json と、件数などの集計（標準出力）
"""
import json
import pathlib
import sys
import urllib.parse
import urllib.request
from collections import defaultdict

HERE = pathlib.Path(__file__).resolve().parent
OUT = HERE.parent / "data" / "world-heritage-sites.json"
ENDPOINT = "https://query.wikidata.org/sparql"
USER_AGENT = "heritage-data-prototype/0.1"  # Wikimedia の利用ルールで User-Agent が必要
CULTURAL = {"(i)", "(ii)", "(iii)", "(iv)", "(v)", "(vi)"}
NATURAL = {"(vii)", "(viii)", "(ix)", "(x)"}


def fetch():
    query = (HERE / "world-heritage.rq").read_text(encoding="utf-8")
    url = ENDPOINT + "?" + urllib.parse.urlencode({"query": query})
    req = urllib.request.Request(
        url, headers={"Accept": "application/sparql-results+json", "User-Agent": USER_AGENT}
    )
    with urllib.request.urlopen(req, timeout=120) as res:
        return json.load(res)


def collect(bindings):
    """1 行 = 1 つの組み合わせなので、Wikidata の項目ごとにまとめる。"""
    items = {}
    for row in bindings:
        get = lambda k: row[k]["value"] if k in row else None
        qid = get("item").rsplit("/", 1)[1]
        it = items.setdefault(qid, {
            "qid": qid, "id": int(get("id")), "en": get("en") or get("mul"), "ja": get("ja"),
            "coords": set(), "countries": {}, "years": set(), "crit": set(),
            "p31": get("p31whs") == "true", "p1435": get("p1435whs") == "true",
            "ended": get("ended") == "true", "sitelinks": int(get("sitelinks") or 0),
            "jawiki": get("jawiki"), "enwiki": get("enwiki"),
        })
        if get("coord"):
            it["coords"].add(get("coord"))
        if get("countryEn") or get("iso3"):
            it["countries"][get("iso3") or get("countryEn")] = {
                "iso2": get("iso2"), "iso3": get("iso3"), "name_en": get("countryEn"),
                "gone": get("countryGone") == "true"}
        if get("year"):
            it["years"].add(int(get("year")))
        if get("crit"):
            it["crit"].add(get("crit"))
    return items


def score(it):
    """同じ ID の候補から 1 つ選ぶときの優先順（大きいほうを選ぶ）。"""
    return (it["p31"], it["p1435"] and bool(it["years"]), it["p1435"], bool(it["crit"]),
            -(min(it["years"]) if it["years"] else 9999))


def category(crit):
    c, n = bool(crit & CULTURAL), bool(crit & NATURAL)
    return "mixed" if c and n else "cultural" if c else "natural" if n else None


# Wikidata の「国」（P17）に、国コードのない項目が入っていることがある
# （オランダ王国の構成国としての「オランダ」など）。
COUNTRY_FIX = {"Netherlands": {"iso2": "NL", "iso3": "NLD", "name_en": "Netherlands", "gone": False}}


def fix_countries(countries):
    """国コードを補い、今の国があれば、今はない国（ソ連、ローマ帝国など）を外す。"""
    fixed = {}
    for c in countries.values():
        if not c["iso3"] and c["name_en"] in COUNTRY_FIX:
            c = COUNTRY_FIX[c["name_en"]]
        fixed[c["iso3"] or c["name_en"]] = c
    current = {k: c for k, c in fixed.items() if c["iso3"] and not c.get("gone")}
    chosen = current or fixed
    return {k: {f: c[f] for f in ("iso2", "iso3", "name_en")} for k, c in chosen.items()}


def point(coords):
    if not coords:
        return None, None
    lon, lat = sorted(coords)[0].removeprefix("Point(").removesuffix(")").split()
    return round(float(lat), 5), round(float(lon), 5)


def main():
    raw = json.load(open(sys.argv[1], encoding="utf-8")) if len(sys.argv) > 1 else fetch()
    overrides = json.loads((HERE / "overrides.json").read_text(encoding="utf-8"))
    items = collect(raw["results"]["bindings"])

    by_id = defaultdict(list)
    for it in items.values():
        if not it["ended"]:
            by_id[it["id"]].append(it)

    sites, ties = [], []
    for sid, cands in sorted(by_id.items()):
        if str(sid) in overrides["exclude"]:
            continue
        chosen_qid = overrides["choose"].get(str(sid))
        if chosen_qid:
            best = next(c for c in cands if c["qid"] == chosen_qid)
        else:
            ranked = sorted(cands, key=score, reverse=True)
            best = ranked[0]
            if len(ranked) > 1 and score(ranked[0]) == score(ranked[1]):
                ties.append((sid, [(c["qid"], c["en"]) for c in ranked]))
        # 登録基準・国は、同じ ID の候補をまとめたほうがもれが少ない
        crit = set().union(*(c["crit"] for c in cands))
        countries = {}
        for c in cands:
            countries.update(c["countries"])
        countries = fix_countries(countries)
        lat, lon = point(best["coords"])
        sites.append({
            "id": sid,
            "wikidata": best["qid"],
            "name_ja": best["ja"],
            "name_en": best["en"],
            "lat": lat,
            "lon": lon,
            "countries": sorted(countries.values(), key=lambda x: x["iso3"] or ""),
            "year": min(best["years"]) if best["years"] else None,
            "category": category(crit),
            "wikipedia_ja": best["jawiki"],
            "wikipedia_en": best["enwiki"],
            "unesco_url": f"https://whc.unesco.org/en/list/{sid}",
        })

    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text(json.dumps({
        "source": "Wikidata (CC0) https://www.wikidata.org/",
        "sites": sites,
    }, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")

    n = len(sites)
    count = lambda f: sum(1 for s in sites if f(s))
    print(f"物件の数: {n}")
    print(f"日本語名あり: {count(lambda s: s['name_ja'])}")
    print(f"緯度経度あり: {count(lambda s: s['lat'] is not None)}")
    print(f"国あり: {count(lambda s: s['countries'])}（複数の国: {count(lambda s: len(s['countries']) > 1)}）")
    print(f"国コード（ISO）がない国を含む: {count(lambda s: any(not c['iso3'] for c in s['countries']))}")
    print(f"登録年あり: {count(lambda s: s['year'])}")
    print(f"区分: " + ", ".join(f"{k}={count(lambda s, k=k: s['category'] == k)}"
                              for k in ("cultural", "natural", "mixed", None)))
    print(f"日本語版 Wikipedia あり: {count(lambda s: s['wikipedia_ja'])}")
    print(f"ルールで選べなかった ID: {len(ties)}")
    for sid, c in ties:
        print(f"  {sid}: " + " / ".join(f"{q} {e}" for q, e in c))


if __name__ == "__main__":
    main()
