#!/usr/bin/env python3
"""Checks what the WFF XML validator does not: the manifest and watch_face_info.xml.
Usage: check-wff-package.py <app-dir> <wff-version>"""
import os, re, sys
import xml.etree.ElementTree as ET

app, version = sys.argv[1], sys.argv[2]
res = os.path.join(app, "src/main/res")
errors = []

# --- AndroidManifest.xml
ns = {"a": "http://schemas.android.com/apk/res/android"}
A = "{http://schemas.android.com/apk/res/android}"
man = ET.parse(os.path.join(app, "src/main/AndroidManifest.xml")).getroot()
application = man.find("application")
if application is None:
    errors.append("manifest: no <application>")
else:
    if application.get(A + "hasCode") != "false":
        errors.append('manifest: <application> must have android:hasCode="false"')
    props = {p.get(A + "name"): p.get(A + "value") for p in application.findall("property")}
    if props.get("com.google.wear.watchface.format.version") != version:
        errors.append(f"manifest: format.version property must be {version}, got {props.get('com.google.wear.watchface.format.version')}")

# --- res/xml/watch_face_info.xml: every field is an element with a value="..." attribute
info = ET.parse(os.path.join(res, "xml/watch_face_info.xml")).getroot()
if info.tag != "WatchFaceInfo":
    errors.append("watch_face_info.xml: root must be <WatchFaceInfo>")
fields = {}
allowed = {"Preview", "Category", "AvailableInRetail", "MultipleInstancesAllowed", "Editable", "FlavorsSupported"}
for child in info:
    if child.tag not in allowed:
        errors.append(f"watch_face_info.xml: unknown element <{child.tag}>")
    if "value" not in child.attrib:
        errors.append(f'watch_face_info.xml: <{child.tag}> needs a value="..." attribute (text content is ignored)')
    fields[child.tag] = child.get("value")
for required in ("Preview", "Category"):
    if required not in fields:
        errors.append(f"watch_face_info.xml: missing <{required}>")
for b in ("AvailableInRetail", "MultipleInstancesAllowed", "Editable", "FlavorsSupported"):
    if b in fields and fields[b] not in ("true", "false") and not (fields[b] or "").startswith("@bool/"):
        errors.append(f"watch_face_info.xml: <{b}> must be true/false, got {fields[b]!r}")
m = re.match(r"@drawable/(\w+)$", fields.get("Preview") or "")
if not m:
    errors.append("watch_face_info.xml: <Preview> must be @drawable/<name>")
else:
    found = any(os.path.splitext(f)[0] == m.group(1) for d in os.listdir(res) if d.startswith("drawable")
                for f in os.listdir(os.path.join(res, d)))
    if not found:
        errors.append(f"watch_face_info.xml: preview drawable {m.group(1)!r} not found")

# --- Editable must be true when the face has settings
wf = open(os.path.join(res, "raw/watchface.xml"), encoding="utf-8").read()
if "<UserConfigurations" in wf and fields.get("Editable") != "true":
    errors.append('watch_face_info.xml: the face has settings, so <Editable value="true" />')

if errors:
    print("\n".join("ERROR " + e for e in errors)); sys.exit(1)
print(f"OK {app}: manifest and watch_face_info.xml look right for WFF {version}")
