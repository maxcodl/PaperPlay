"""Writes the GraalVM metadata for the app's JNA interfaces, callbacks and structures, read from the compiled classes.

    python scripts/jna_metadata.py <out.json> <classes folder>...
"""
import json, os, struct, sys

def read(path):
    """(name, superclass, interfaces) of a class file."""
    b = open(path, "rb").read(); n = struct.unpack(">H", b[8:10])[0]; i = 10; k = 1; cp = {}
    while k < n:
        t = b[i]
        if t == 1:
            ln = struct.unpack(">H", b[i + 1:i + 3])[0]; cp[k] = b[i + 3:i + 3 + ln].decode("utf-8", "replace"); i += 3 + ln
        elif t == 7: cp[k] = struct.unpack(">H", b[i + 1:i + 3])[0]; i += 3
        elif t in (8, 16, 19, 20): i += 3
        elif t == 15: i += 4
        elif t in (5, 6): i += 9; k += 1
        else: i += 5
        k += 1
    acc, this, sup, cnt = struct.unpack(">4H", b[i:i + 8])
    name = lambda x: cp[cp[x]] if x else None
    return name(this), name(sup), [name(x) for x in struct.unpack(f">{cnt}H", b[i + 8:i + 8 + 2 * cnt])], bool(acc & 0x200)

LIBS = {"com/sun/jna/Library", "com/sun/jna/win32/StdCallLibrary"}
CALLBACKS = {"com/sun/jna/Callback", "com/sun/jna/win32/StdCallLibrary$StdCallCallback"}
STRUCTS = {"com/sun/jna/Structure"}

classes = [read(os.path.join(d, f)) for root in sys.argv[2:] for d, _, fs in os.walk(root) for f in fs if f.endswith(".class")]
out = []
for name, sup, faces, is_interface in sorted(classes):
    dotted = name.replace("/", ".")
    if is_interface and (LIBS | CALLBACKS) & set(faces):
        out += [{"type": {"proxy": [dotted]}}, {"type": dotted, "allDeclaredMethods": True, "allPublicMethods": True, "allDeclaredFields": True}]
        if CALLBACKS & set(faces): out[-1]["jniAccessible"] = True
    elif sup in STRUCTS:
        out.append({"type": dotted, "allDeclaredConstructors": True, "allPublicConstructors": True, "allDeclaredFields": True, "allPublicFields": True, "allDeclaredMethods": True})
    elif CALLBACKS & set(faces) or any(f.endswith(("Proc", "Fn")) for f in faces):  # a class or lambda that native code calls back
        out.append({"type": dotted, "allDeclaredMethods": True, "allPublicMethods": True, "jniAccessible": True})
assert out, "no JNA classes found"
# jna-platform's Windows encryption (Crypt32Util), which seals the saved logins.
W = "com.sun.jna.platform.win32."
for lib in ("Crypt32", "Kernel32"):
    out += [{"type": {"proxy": [W + lib]}}, {"type": W + lib, "allDeclaredMethods": True, "allPublicMethods": True, "allDeclaredFields": True}]
for s in ("WinCrypt$DATA_BLOB", "WinCrypt$DATA_BLOB$ByReference", "WinCrypt$CRYPTPROTECT_PROMPTSTRUCT", "WinDef$HWND", "WinNT$HANDLE"):
    out.append({"type": W + s, "allDeclaredConstructors": True, "allPublicConstructors": True, "allDeclaredFields": True, "allPublicFields": True, "allDeclaredMethods": True})
os.makedirs(os.path.dirname(sys.argv[1]), exist_ok=True)
json.dump({"reflection": out}, open(sys.argv[1], "w", encoding="utf-8", newline="\n"), indent=1)
print(len(out), "entries"); print("\n".join(sorted({json.dumps(e["type"]) for e in out})))
