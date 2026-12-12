"""Remove the original agreement flow and the retired pages from the pinned APK."""
from pathlib import Path
import os
import struct
import subprocess

from colors import chunks

LAYOUTS = {"activity_about", "activity_share", "dialog_brought", "dialog_detail", "layout_activity_web_view"}
REMOVED_IDS = {0x0b: {0x1c, 0x1e, 0x32, 0x33, 0x3b},
               0x0f: {0x7b, 0x7c, 0x85, 0xa3, 0xa4, 0xa5, 0xa6, 0xa7}}


def removed_file(name):
    p = Path(name)
    return p.parent.name.startswith("layout") and p.stem in LAYOUTS and p.suffix == ".xml"


def remove_resources(original):
    data = bytearray(original)
    # The global string pool is UTF-8 and has no style spans in version 1.8.1.
    pool = 12
    kind, head, size, count, styles, flags, start, _ = struct.unpack_from("<HH6I", data, pool)
    assert kind == 1 and flags == 0x100 and not styles
    offsets = list(struct.unpack_from(f"<{count}I", data, pool + head))
    used, removed, found = set(), set(), set()
    for base, kind, head, length in chunks(data, 12, len(data)):
        if kind != 0x200:
            continue
        for pos, kind, head, length in chunks(data, base + head, base + length):
            if kind != 0x201:
                continue
            typ = data[pos+8]
            entries, values = struct.unpack_from("<II", data, pos+12)
            assert data[pos+9] == 0
            for i in range(entries):
                slot = pos + head + 4*i
                off, = struct.unpack_from("<I", data, slot)
                if off == 0xffffffff:
                    continue
                entry = pos + values + off
                n, flags = struct.unpack_from("<HH", data, entry)
                erase = i in REMOVED_IDS.get(typ, ())
                if erase:
                    found.add((typ,i))
                    struct.pack_into("<I", data, slot, 0xffffffff)
                if flags & 1:
                    maps, = struct.unpack_from("<I", data, entry+12)
                    value_offsets = range(entry+n+4, entry+n+12*maps, 12)
                else:
                    value_offsets = (entry+n,)
                for v in value_offsets:
                    if data[v+3] == 3:
                        idx, = struct.unpack_from("<I", data, v+4)
                        (removed if erase else used).add(offsets[idx])
    assert found == {(t,i) for t,ids in REMOVED_IDS.items() for i in ids}
    # Erase the content as well as its resource entries. Other resources can share
    # a pool offset, so scrub only data with no remaining references.
    boundaries = sorted(set(offsets) | {size-start})
    ends = dict(zip(boundaries,boundaries[1:]))
    for off in removed - used:
        begin, end = pool+start+off, pool+start+ends[off]
        data[begin:end] = bytes(end-begin)
    return bytes(data)


def rebuild_dex(original, temp):
    cp = os.environ.get("SMALI_CLASSPATH")
    def tool(name, *args):
        exe = ["java", "-cp", cp, f"org.jf.{name}.Main"] if cp else [name]
        subprocess.run([*exe, *map(str,args)], check=True)
    dex = temp/"original.dex"
    dex.write_bytes(original)
    src = temp/"smali"
    tool("baksmali", "disassemble", dex, "-o", src)
    # Preserve the runtime permission request and its denial handling. Once
    # permissions are granted, continue directly to the existing BLE startup.
    cb = src/"c/c/a/v.smali"
    code = cb.read_text()
    begin = code.index("    sget v0, Lc/c/a/x;->u:I")
    end = code.index("    invoke-virtual {p1}, Lc/c/a/x;->F()V", begin)
    assert '"accept_detail"' in code[begin:end]
    cb.write_text(code[:begin] + code[end:])
    main = src/"com/lvgg/text2blue/MainActivity.smali"
    code = main.read_text()
    begin = code.index("    :cond_78\n",code.index(".method public onOptionsItemSelected("))
    end = code.index("    :cond_94\n",begin)
    assert "ui/AboutActivity;" in code[begin:end] and "ui/ShareActivity;" in code[begin:end]
    main.write_text(code[:begin]+"    :cond_78\n"+code[end:])
    classes = ["com/lvgg/text2blue/WebViewActivity","com/lvgg/text2blue/ui/AboutActivity",
               "com/lvgg/text2blue/ui/ShareActivity","c/c/a/w"]
    classes += ["c/c/a/d0/"+n for n in ("a","c","d")]
    classes += ["c/c/a/e0/"+n for n in ("a","b","c","d","e","f","g","j","k","q","s","s$a")]
    for name in classes:
        (src/(name+".smali")).unlink()
    # Route only the chat send button through the message-boundary writer.
    send = src/"c/c/a/l.smali"
    code = send.read_text()
    original_call = "invoke-virtual {p1, v0, v3}, Lcom/lvgg/text2blue/MainActivity;->N("
    assert code.count(original_call) == 1 and '"GBK"' in code
    send.write_text(code.replace(original_call, "invoke-static {p1, v0, v3}, Lio/github/medmium/text2blue/ScreenActivity;->sendMessage(Lcom/lvgg/text2blue/MainActivity;"))
    out = temp/"base.dex"
    tool("smali", "assemble", src, "-o", out)
    result = out.read_bytes()
    assert b"accept_detail" not in result and b"WebViewActivity;" not in result
    return result
