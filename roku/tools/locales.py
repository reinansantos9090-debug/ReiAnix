"""Build compact TV dictionaries from the existing Android translations.

Match literal TV labels against Android resource keys in Portuguese/English.
Only exact, unambiguous matches are reused. Never translate user content.
Unmatched Roku text deliberately falls back to its English literal.
"""
import json
import re
from pathlib import Path
from xml.etree import ElementTree as ET

ROOT = Path(__file__).resolve().parents[2]
RES = ROOT / "android/app/src/main/res"
COMPONENTS = ROOT / "roku/channel/components"
LANGUAGES = ["pt","en","es","bg","bn","cs","da","de","el","fi","fil","fr","hi","hu","id","it","ja","ko","ms","nb","nl","pl","ro","ru","sv","th","tr","uk","vi","zh"]
QUALIFIERS = {"pt": "pt-rBR", "id": "in", "fil": "b+fil", "zh": "b+zh+Hans"}

def strings(path):
    if not path.exists():
        return {}
    root = ET.parse(path).getroot()
    values = {}
    for node in root.findall("string"):
        name = node.get("name")
        value = "".join(node.itertext()).strip().replace(r"\'", "'").replace(r'\"', '"')
        if name and value and "%" not in value and "\\n" not in value and not value.startswith("@"):
            values[name] = value
    return values

def labels():
    pattern = re.compile(r'rxTextLocale\("([^"]*)",\s*"([^"]*)",\s*"[^"]*"\)')
    result = {}
    for path in COMPONENTS.glob("*.brs"):
        for pt, en in pattern.findall(path.read_text(encoding="utf-8")):
            result[pt.strip()] = en.strip()
    return result

def dictionaries():
    default = strings(RES / "values/strings.xml")
    pt = {**default, **strings(RES / "values-pt-rBR/strings.xml")}
    en = {**default, **strings(RES / "values-en/strings.xml")}
    matching = {}
    for portuguese, english in labels().items():
        candidates = [key for key, val in pt.items() if val == portuguese]
        both = [key for key in candidates if en.get(key) == english]
        if len(both) == 1:
            matching[portuguese] = both[0]
        elif len(candidates) == 1:
            matching[portuguese] = candidates[0]
        else:
            candidates = [key for key, val in en.items() if val == english]
            if len(candidates) == 1:
                matching[portuguese] = candidates[0]
    for code in LANGUAGES:
        if code in {"pt", "en", "es"}:
            continue
        qualifier = QUALIFIERS.get(code, code)
        local = strings(RES / f"values-{qualifier}/strings.xml")
        values = {label: local[key] for label, key in matching.items() if key in local}
        yield code, json.dumps(values, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
