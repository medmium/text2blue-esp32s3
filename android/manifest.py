"""Edit launcher metadata in the pinned 1.8.1 binary XML, retaining all resource IDs."""
import struct

PACKAGE = "io.github.medmium.text2blue.screen"
ACTIVITY = "io.github.medmium.text2blue.ScreenActivity"
LABEL = "跨屏通·屏控版"
VERSION = "1.8.1-screen.20"
OLD_PAGES = {"com.lvgg.text2blue.ui.ShareActivity", "com.lvgg.text2blue.ui.AboutActivity",
             "com.lvgg.text2blue.WebViewActivity"}

def u16(b, i): return struct.unpack_from("<H", b, i)[0]
def u32(b, i): return struct.unpack_from("<I", b, i)[0]
def put(b, i, n): struct.pack_into("<I", b, i, n)

def edit(xml):
    root_size = u16(xml, 2)
    assert u16(xml, 0) == 3 and u32(xml, 4) == len(xml)
    chunks, edits = [], []
    p = root_size
    while p < len(xml):
        size = u32(xml, p+4)
        assert size >= 8 and p+size <= len(xml)
        chunks.append(bytearray(xml[p:p+size]))
        p += size
    pool = chunks[0]
    count, styles, flags, start, style_start = struct.unpack_from("<5I", pool, 8)
    assert u16(pool, 0)==1 and u16(pool, 2)==28 and not (styles or flags or style_start)
    strings = []
    for i in range(count):
        off = start + u32(pool, 28+4*i)
        length = u16(pool, off)
        assert length < 32768
        strings.append(pool[off+2:off+2+2*length].decode("utf-16le"))
    def index(value):
        if value not in strings: strings.append(value)
        return strings.index(value)
    retained = [pool]
    removed = set()
    skip_depth = 0
    for c in chunks[1:]:
        if skip_depth:
            if u16(c, 0)==0x102: skip_depth += 1
            elif u16(c, 0)==0x103: skip_depth -= 1
            continue
        retained.append(c)
        if u16(c, 0)!=0x102: continue
        elem = strings[u32(c,20)]
        offsets = range(16+u16(c,24),16+u16(c,24)+u16(c,26)*u16(c,28),u16(c,26))
        attrs = {strings[u32(c,i+4)]:i for i in offsets}
        activity_name = strings[u32(c,attrs["name"]+16)] if elem=="activity" else None
        if activity_name in OLD_PAGES:
            removed.add(activity_name)
            retained.pop()
            skip_depth=1
            continue
        launcher = activity_name=="com.lvgg.text2blue.MainActivity"
        changes = {}
        if elem=="manifest": changes.update(package=PACKAGE,versionCode=21,versionName=VERSION)
        if elem=="application" or launcher: changes["label"]=LABEL
        if launcher: changes["name"]=ACTIVITY
        for key,value in changes.items():
            i=attrs[key]
            if isinstance(value,int):
                assert c[i+15]==16
                put(c,i+8,0xffffffff);put(c,i+16,value)
            else:
                k=index(value);put(c,i+8,k);c[i+15]=3;put(c,i+16,k)
            edits.append((elem,key))
    assert len(edits)==6 and removed==OLD_PAGES and skip_depth==0
    chunks=retained
    data=bytearray();offsets=bytearray()
    for s in strings:
        raw=s.encode("utf-16le");offsets.extend(struct.pack("<I",len(data)))
        data.extend(struct.pack("<H",len(raw)//2)+raw+b"\0\0")
    data.extend(b"\0"*(-len(data)%4))
    h=pool[:28];put(h,8,len(strings));put(h,20,28+len(offsets));put(h,4,28+len(offsets)+len(data))
    chunks[0]=h+offsets+data
    root=bytearray(xml[:root_size]);put(root,4,len(root)+sum(map(len,chunks)))
    return root+b"".join(chunks)
