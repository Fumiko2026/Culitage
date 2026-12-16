"""世界遺産と国のデータから、Flyway のマイグレーション（SQL）を作る。

入力:
  - 世界遺産：Wikidata から取り出した JSON（prototype/wikidata/build_sites.py が作る）
  - 国：Natural Earth の国境データ（GeoJSON。日本語名と大陸を使う）

出力:
  - INSERT ... ON CONFLICT DO UPDATE の SQL。初回（V2）にも、年 1 回の更新（新しい番号のマイグレーション）にも使える。
    更新でなくなった遺産は消さない（投稿が残っているかもしれないため）。消すかどうかは、そのときに手で決める。

使い方:
  python3 tools/heritage/make_migration.py > backend/src/main/resources/db/migration/V2__heritage_data.sql
"""

import argparse
import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
DEFAULT_SITES = ROOT / "prototype/data/world-heritage-sites.json"
DEFAULT_COUNTRIES = ROOT / "prototype/screens/public/data/countries.geojson"
FIRST_INSCRIPTION_YEAR = 1978


def q(value):
    """SQL のリテラルにする（文字列は ' を重ねてエスケープする）。"""
    if value is None:
        return "NULL"
    if isinstance(value, (int, float)):
        return repr(value)
    return "'" + str(value).replace("'", "''") + "'"


def country_code(props):
    # ISO_A3_EH を使う。フランス・ノルウェーなどは -99 なので ADM0_A3 で補う（docs/prototype-results.md）
    code = props.get("ISO_A3_EH")
    return props["ADM0_A3"] if code in (None, "-99") else code


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--sites", type=Path, default=DEFAULT_SITES)
    parser.add_argument("--countries", type=Path, default=DEFAULT_COUNTRIES)
    args = parser.parse_args()

    data = json.loads(args.sites.read_text(encoding="utf-8"))
    sites = sorted(data["sites"], key=lambda s: s["id"])
    borders = {country_code(f["properties"]): f["properties"]
               for f in json.loads(args.countries.read_text(encoding="utf-8"))["features"]}

    used = sorted({c["iso3"] for s in sites for c in s["countries"]})
    missing = [c for c in used if c not in borders]
    if missing:
        sys.exit(f"国境データにない国があります: {missing}")

    out = sys.stdout
    out.write("-- 世界遺産と国のデータ。tools/heritage/make_migration.py で作った（手で書き換えない）。\n")
    out.write(f"-- 出典：世界遺産は {data.get('source', 'Wikidata (CC0)')}、国の日本語名と大陸は Natural Earth（パブリックドメイン）。\n")
    out.write(f"-- 世界遺産 {len(sites)} 件、国 {len(used)} か国。\n\n")

    out.write("INSERT INTO countries (code, name_ja, name_en, continent) VALUES\n")
    rows = []
    for code in used:
        p = borders[code]
        rows.append(f"    ({q(code)}, {q(p['NAME_JA'])}, {q(p['NAME_EN'])}, {q(p['CONTINENT'])})")
    out.write(",\n".join(rows))
    out.write("\nON CONFLICT (code) DO UPDATE SET\n"
              "    name_ja = EXCLUDED.name_ja, name_en = EXCLUDED.name_en, continent = EXCLUDED.continent;\n\n")

    out.write("INSERT INTO sites (id, wikidata_qid, name_ja, name_en, latitude, longitude, inscribed_year, category,"
              " wikipedia_ja_url, wikipedia_en_url) VALUES\n")
    rows = []
    for s in sites:
        year = s["year"]
        # 世界遺産の登録は 1978 年から。それより前の年は Wikidata の誤り（例：セレンゲティ国立公園の 1960 年は
        # 国立公園になった年）なので、空にする（画面には「—」と出る）
        if year is not None and year < FIRST_INSCRIPTION_YEAR:
            print(f"登録年を空にした: {s['id']} {s['name_en']} {year}", file=sys.stderr)
            year = None
        rows.append("    (" + ", ".join(q(v) for v in (
            s["id"], s["wikidata"], s["name_ja"], s["name_en"], s["lat"], s["lon"], year, s["category"],
            s["wikipedia_ja"], s["wikipedia_en"])) + ")")
    out.write(",\n".join(rows))
    out.write("\nON CONFLICT (id) DO UPDATE SET\n"
              "    wikidata_qid = EXCLUDED.wikidata_qid, name_ja = EXCLUDED.name_ja, name_en = EXCLUDED.name_en,\n"
              "    latitude = EXCLUDED.latitude, longitude = EXCLUDED.longitude,"
              " inscribed_year = EXCLUDED.inscribed_year,\n"
              "    category = EXCLUDED.category, wikipedia_ja_url = EXCLUDED.wikipedia_ja_url,"
              " wikipedia_en_url = EXCLUDED.wikipedia_en_url;\n\n")

    # 遺産と国は、取り込んだ遺産の分を入れ直す
    ids = ", ".join(str(s["id"]) for s in sites)
    out.write(f"DELETE FROM site_countries WHERE site_id IN ({ids});\n\n")
    out.write("INSERT INTO site_countries (site_id, country_code) VALUES\n")
    rows = [f"    ({s['id']}, {q(c['iso3'])})" for s in sites for c in sorted(s["countries"], key=lambda c: c["iso3"])]
    out.write(",\n".join(rows))
    out.write(";\n")


if __name__ == "__main__":
    main()
