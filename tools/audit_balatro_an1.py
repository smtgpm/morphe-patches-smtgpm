#!/usr/bin/env python3
"""Security audit of a Balatro AN1 APK patched with the smtgpm Balatro patches.

Checks that the patched APK keeps nothing of AN1's additions, cannot reach the network, and
exposes nothing to other apps beyond the launcher. Exits 1 if any check fails.

    python3 -I tools/audit_balatro_an1.py PATCHED.apk [--reference PLAY_STORE_DIR] [--serial SERIAL]

--reference  folder with the Play Store split APKs (base.apk + config.*.apk): compares assets
             and native libraries with the official build.
--serial     adb serial of a test device or emulator (rooted, e.g. an AVD with `adb root`):
             installs the APK, runs it, and checks the running process. Never a personal phone:
             the install replaces any Balatro already there and its data.

Needs: apktool, readelf (binutils), and adb for --serial.
"""

import argparse
import hashlib
import re
import shutil
import subprocess
import sys
import tempfile
import time
import zipfile
from pathlib import Path

PKG = "com.playstack.balatro.android"
ACTIVITY = "org.love2d.android.PlatformActivity"

ALLOWED_PERMISSIONS = {"android.permission.VIBRATE", f"{PKG}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"}
ALLOWED_EXPORTED = {ACTIVITY}

# AN1's classes stay in the dex as dead code (the patcher cannot delete classes).
AN1_CLASSES = {
    "org/libsdl/app/services/Event": "every void method",
    "com/android/unityengine/UnityPIayerNativeActivity": "Init",
}
DECRYPTOR = "La1/b2/c3;"
# Text AN1 added, plain and in the base64 form its code stores it in.
AN1_MARKERS = [b"an1build", b"AN1.COM", b"aHR0cHM6Ly9hbjFidWlsZC5jb20v", b"ICAgQU4xLkNPTSAg", b"an1.com"]

# Libraries an APK may depend on: Android's own, plus those bundled in the APK.
SYSTEM_LIBS = {"libc.so", "libm.so", "libdl.so", "liblog.so", "libandroid.so", "libEGL.so",
               "libGLESv1_CM.so", "libGLESv2.so", "libGLESv3.so", "libOpenSLES.so", "libz.so",
               "libjnigraphics.so", "libaaudio.so", "libmediandk.so", "libvulkan.so", "libstdc++.so"}

# Game-script changes the patches make, and nothing else.
LUA_CHANGES = {
    "assets/game.lua": {("if G.SETTINGS.skip_splash == 'Yes' then ", "if true then -- Morphe: skip intro "),
                        ("if not G.offline_warned and love.platform and love.platform.isOffline then",
                         "if false then -- Morphe: no offline warning")},
}
FAST_FORWARD_MARK = "-- Morphe: fast-forward button for the scoring animation"

results = []


def check(name, ok, detail=""):
    results.append((name, bool(ok), detail))
    print(f"[{'PASS' if ok else 'FAIL'}] {name}" + (f": {detail}" if detail else ""))


def run(*cmd, check_rc=True, **kw):
    return subprocess.run(cmd, check=check_rc, capture_output=True, text=True, **kw).stdout


def first_instruction(smali_text, method_re):
    """First real instruction of each method whose .method line matches method_re."""
    out = {}
    for m in re.finditer(r"^\.method ([^\n]*)\n(.*?)^\.end method", smali_text, re.M | re.S):
        if not re.search(method_re, m.group(1)):
            continue
        for line in m.group(2).splitlines():
            line = line.strip()
            if line and not line.startswith((".", "#", ":")):
                out[m.group(1)] = line
                break
    return out


def smali_files(root):
    return [p for d in sorted(root.glob("smali*")) for p in d.rglob("*.smali")]


def find_class(root, name):
    hits = [p for d in root.glob("smali*") for p in [d / f"{name}.smali"] if p.exists()]
    return hits[0] if hits else None


def static_checks(apk, work):
    dec = work / "dec"
    run("apktool", "d", "-f", "-q", "-o", str(dec), str(apk))
    manifest = (dec / "AndroidManifest.xml").read_text()

    # Manifest
    perms = set(re.findall(r'<uses-permission[^>]*android:name="([^"]+)"', manifest))
    check("Only vibration permission requested", perms <= ALLOWED_PERMISSIONS,
          ", ".join(sorted(perms - ALLOWED_PERMISSIONS)))
    check("No package-visibility <queries>", "<queries" not in manifest)
    exported = set()
    for m in re.finditer(r"<(activity|activity-alias|service|receiver|provider)\b([^>]*?)(/>|>(.*?)</\1>)",
                         manifest, re.S):
        attrs, body = m.group(2), m.group(4) or ""
        name = re.search(r'android:name="([^"]+)"', attrs).group(1)
        flag = re.search(r'android:exported="(\w+)"', attrs)
        if (flag.group(1) == "true") if flag else ("<intent-filter" in body):
            exported.add(name)
    check("Only the launcher activity is exported", exported <= ALLOWED_EXPORTED,
          ", ".join(sorted(exported - ALLOWED_EXPORTED)))
    bools = (dec / "res/values/bools.xml").read_text()
    check("Launcher ignores files passed by intent (embed=true)", '<bool name="embed">true</bool>' in bools)

    # Files
    with zipfile.ZipFile(apk) as z:
        names = z.namelist()
    libs = [n for n in names if n.startswith("lib/")]
    check("AN1 string decryptor library removed", not any("libaaaaaaaa" in n for n in libs))
    check("No PairIP library", not any("pairip" in n.lower() for n in names))
    check("No extra dex or code files", not [n for n in names if re.search(r"\.(dex|jar|apk|zip)$", n)
                                             and not re.fullmatch(r"classes\d*\.dex", n)],
          ", ".join(n for n in names if n.endswith((".jar", ".apk", ".zip"))))

    # Code
    smali = smali_files(dec)
    texts = {p: p.read_text(errors="replace") for p in smali}
    callers = [str(p.relative_to(dec)) for p, t in texts.items() if DECRYPTOR in t and "a1/b2/c3.smali" not in str(p)]
    check("Nothing calls AN1's string decryptor", not callers, ", ".join(callers[:5]))
    c3 = find_class(dec, "a1/b2/c3")
    if c3:
        check("Decryptor never loads its library", first_instruction(c3.read_text(), r"<clinit>")
              .get("static constructor <clinit>()V") == "return-void")
    event = find_class(dec, "org/libsdl/app/services/Event")
    if event:
        firsts = {m: i for m, i in first_instruction(event.read_text(), r"\)V$").items() if "<init>" not in m}
        live = [m for m, i in firsts.items() if i != "return-void"]
        check("AN1 update checker disabled (every method returns at once)", len(firsts) >= 5 and not live,
              "; ".join(live) or f"{len(firsts)} methods")
    toast = find_class(dec, "com/android/unityengine/UnityPIayerNativeActivity")
    if toast:
        check("AN1 pop-up disabled", first_instruction(toast.read_text(), r"Init\(")
              .get("public static Init(Landroid/content/Context;)V") == "return-void")
    # The disabled AN1 classes still hold their (now unreachable) base64 strings.
    def is_dead(path):  # an AN1 class or one of its compiler-made helpers (Event$$ExternalSyntheticLambda0, ...)
        rel = str(path.relative_to(dec)).split("/", 1)[1]
        return any(rel == f"{c}.smali" or rel.startswith(f"{c}$") for c in AN1_CLASSES)
    marker_hits = sorted({f"{m.decode()} in {p.relative_to(dec)}" for m in AN1_MARKERS for p, t in texts.items()
                          if m.decode() in t and not is_dead(p)})
    check("No AN1 text outside the disabled AN1 classes", not marker_hits, ", ".join(marker_hits))
    an1_refs = sorted({str(p.relative_to(dec)) for p, t in texts.items() if not is_dead(p)
                       and any(f"L{c};" in t for c in AN1_CLASSES)} - {
        "smali_classes2/org/libsdl/app/SDLActivity.smali", "smali_classes2/org/love2d/android/PlatformActivity.smali"})
    check("AN1 classes only referenced from their two original call sites", not an1_refs, ", ".join(an1_refs))
    activity = find_class(dec, "org/love2d/android/PlatformActivity").read_text()
    firsts = first_instruction(activity, r"(isInternetAvailable|initializeSingular|platformInitialize)\(\)")
    check("isInternetAvailable() always false", firsts.get("public isInternetAvailable()Z") == "const/4 v0, 0x0")
    check("Singular tracker never started", firsts.get("private initializeSingular()V") == "return-void")
    loaders = sorted({str(p.relative_to(dec)).split("/", 1)[1] for p, t in texts.items()
                      if re.search(r"Ldalvik/system/(DexClassLoader|InMemoryDexClassLoader|BaseDexClassLoader);-><init>"
                                   r"|Ljava/lang/Runtime;->exec|Ljava/lang/ProcessBuilder;-><init>", t)})
    check("No code loading or shell commands", not loaders, ", ".join(loaders))

    # Native libraries
    allowed = SYSTEM_LIBS | {Path(n).name for n in libs}
    with zipfile.ZipFile(apk) as z:
        for n in libs:
            z.extract(n, work / "z")
    bad = {}
    for n in libs:
        needed = re.findall(r"\(NEEDED\).*\[(.+)\]", run("readelf", "-dW", str(work / "z" / n)))
        extra = [x for x in needed if x not in allowed]
        if extra:
            bad[n] = extra
    check("Native libraries only link Android's and their own libraries", not bad, str(bad))
    lib_markers = sorted({m.decode() for n in libs for m in AN1_MARKERS if m in (work / "z" / n).read_bytes()})
    check("No AN1 text in native libraries", not lib_markers, ", ".join(lib_markers))
    return dec


def reference_checks(apk, ref, work):
    refz = work / "ref"
    for split in sorted(ref.glob("*.apk")):
        with zipfile.ZipFile(split) as z:
            z.extractall(refz)
    with zipfile.ZipFile(apk) as z:
        assets = {n: z.read(n) for n in z.namelist() if n.startswith("assets/") and not n.endswith("/")}
    official = {str(p.relative_to(refz)): p.read_bytes() for p in (refz / "assets").rglob("*") if p.is_file()}
    # PairIP keeps its encrypted code in random-named root assets; the dexopt profile is a build output.
    official = {n: b for n, b in official.items()
                if not re.fullmatch(r"assets/[A-Za-z0-9]{16}", n) and not n.startswith("assets/dexopt/")}
    assets = {n: b for n, b in assets.items() if not n.startswith("assets/dexopt/")}
    added = sorted(set(assets) - set(official))
    check("No assets added to the game", not added, ", ".join(added[:10]))
    changed = sorted(n for n in set(assets) & set(official) if assets[n] != official[n])
    unexpected = []
    for n in changed:
        old, new = official[n].decode(errors="replace"), assets[n].decode(errors="replace")
        if n == "assets/info.txt":  # Singular SDK build info, part of the newer 1.9 wrapper
            continue
        if n in LUA_CHANGES:
            for a, b in LUA_CHANGES[n]:
                old = old.replace(a, b, 1)
            if old != new:
                unexpected.append(n)
        elif n == "assets/main.lua":
            if not (new.startswith(old.rstrip()) and FAST_FORWARD_MARK in new[len(old.rstrip()):]):
                unexpected.append(n)
        else:
            unexpected.append(n)
    check("Game scripts and assets match the Play Store build, except the patches' own edits",
          not unexpected, ", ".join(unexpected))

    with zipfile.ZipFile(apk) as z:
        libs = {Path(n).name for n in z.namelist() if n.startswith("lib/arm64-v8a/")}
    ref_libs = {p.name for p in (refz / "lib/arm64-v8a").glob("*.so")}
    check("No native library added (arm64)", libs <= ref_libs, ", ".join(sorted(libs - ref_libs)))
    for name in sorted(libs & ref_libs):
        mine = imports(work / "z/lib/arm64-v8a" / name)
        theirs = imports(refz / "lib/arm64-v8a" / name) - {"ExecuteProgram"}
        net = {"socket", "connect", "sendto", "sendmsg", "getaddrinfo", "gethostbyname", "dlopen", "system",
               "popen", "execve", "execv", "fork"}
        new = (mine - theirs) & net
        check(f"{name}: no network or process import added", not new, ", ".join(sorted(new)))


def imports(path):
    out = run("nm", "-D", "--undefined-only", str(path), check_rc=False)
    return {line.split()[-1].split("@")[0] for line in out.splitlines() if line.strip()}


def adb(serial, *args, check_rc=False):
    return run("adb", "-s", serial, *args, check_rc=check_rc)


def device_checks(apk, serial):
    data = f"/data/data/{PKG}"
    adb(serial, "root")
    time.sleep(3)
    adb(serial, "uninstall", PKG)
    out = adb(serial, "install", str(apk))
    check("Installs on the test device", "Success" in out, out.strip()[-200:])
    uid = re.search(r"(?:userId|appId)=(\d+)", adb(serial, "shell", "dumpsys", "package", PKG)).group(1)
    adb(serial, "logcat", "-c")
    adb(serial, "shell", "monkey", "-p", PKG, "-c", "android.intent.category.LAUNCHER", "1")
    time.sleep(30)
    pid = adb(serial, "shell", "pidof", PKG).strip()
    check("Game is running 30 s after launch", pid.isdigit())
    if not pid.isdigit():
        return

    tc = adb(serial, "shell", "dumpsys", "connectivity", "trafficcontroller")
    m = re.search(rf"^\s*{uid} (\S.*)$", tc, re.M)
    check("Kernel network filter: app has no internet permission",
          m is not None and "INTERNET" not in m.group(1), m.group(1) if m else f"uid {uid} not listed")
    groups = re.search(r"Groups:\s*(.*)", adb(serial, "shell", "cat", f"/proc/{pid}/status")).group(1).split()
    check("Process is not in the inet group (3003)", "3003" not in groups, " ".join(groups))
    inet = ""
    for table in ("tcp", "tcp6", "udp", "udp6", "raw", "raw6"):
        for line in adb(serial, "shell", "cat", f"/proc/net/{table}").splitlines()[1:]:
            cols = line.split()
            if len(cols) > 7 and cols[7] == uid:
                inet += f"{table}: {line.strip()}\n"
    check("No internet socket owned by the app", not inet, inet.strip())

    adb(serial, "shell", "am", "start", "-n", f"{PKG}/{ACTIVITY}", "-d", "file:///sdcard/Download/x.love")
    time.sleep(3)
    log = adb(serial, "logcat", "-d")
    check("Intent with a game file is ignored", "Received file://" not in log)
    check("No crash", f"Process: {PKG}" not in log and "FATAL EXCEPTION" not in log)
    check("Play billing unreachable", "Billing service unavailable" in log or "result: 3" in log
          or "BillingClient" not in log)

    files = adb(serial, "shell", "ls", "-R", f"{data}/shared_prefs", f"{data}/databases", f"{data}/files")
    # AN1's preference files: lihqqwgghn (update checker), IsUnityEngine (pop-up shown once).
    found = re.findall(r"\S*(?:singular|lihqqwgghn|IsUnityEngine|pref-event-index)\S*", files, re.I)
    check("No AN1 or Singular data stored", not found, ", ".join(found))
    queued = adb(serial, "shell", "sqlite3", f"{data}/databases/com.google.android.datatransport.events",
                 "'select count(*) from events'").strip()
    check("Google telemetry queue is empty", queued in ("0", "") or "no such" in queued, queued)
    check("Game saves are written to private storage", "1-profile.jkr" in files)


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("apk", type=Path)
    ap.add_argument("--reference", type=Path)
    ap.add_argument("--serial")
    args = ap.parse_args()
    for tool in ["apktool", "readelf", "nm"] + (["adb"] if args.serial else []):
        if not shutil.which(tool):
            sys.exit(f"{tool} not found")
    print(f"APK: {args.apk} (sha256 {hashlib.sha256(args.apk.read_bytes()).hexdigest()})")
    with tempfile.TemporaryDirectory() as tmp:
        work = Path(tmp)
        static_checks(args.apk, work)
        if args.reference:
            reference_checks(args.apk, args.reference, work)
    if args.serial:
        device_checks(args.apk, args.serial)
    failed = [r for r in results if not r[1]]
    print(f"\n{len(results) - len(failed)}/{len(results)} checks passed")
    sys.exit(1 if failed else 0)


if __name__ == "__main__":
    main()
