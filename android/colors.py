"""Apply the chat palette to the pinned base APK's six named theme colors."""
import struct

# Entry index in R.color, original ARGB, replacement ARGB.
COLORS = {
    0x2e: (0xff3a89d1, 0xff23604c),  # colorAccent
    0x32: (0xfff9f9f9, 0xffffffff),  # colorEditorBG
    0x37: (0xffdadada, 0xfff4f5f0),  # colorMessageListBG
    0x38: (0xff3a89d1, 0xff235943),  # colorPrimary
    0x39: (0xff3a89d1, 0xff183f38),  # colorPrimaryDark
    0x3a: (0xff6699ff, 0xff235943),  # colorPrimarySecond
}


def chunks(data, start, end):
    while start < end:
        kind, header, size = struct.unpack_from('<HHI', data, start)
        assert 8 <= header <= size <= end - start
        yield start, kind, header, size
        start += size


def apply_palette(original):
    data = bytearray(original)
    table, header, size = struct.unpack_from('<HHI', data)
    assert table == 2 and size == len(data)
    found = set()
    for base, kind, head, length in chunks(data, header, size):
        if kind != 0x200 or struct.unpack_from('<I', data, base+8)[0] != 0x7f:
            continue
        for pos, kind, head, length in chunks(data, base+head, base+length):
            if kind != 0x201 or data[pos+8] != 5:
                continue
            count, entries = struct.unpack_from('<II', data, pos+12)
            assert data[pos+9] == 0 and count > max(COLORS)
            for index, (old, new) in COLORS.items():
                offset, = struct.unpack_from('<I', data, pos+head+index*4)
                if offset == 0xffffffff:
                    continue
                entry = pos + entries + offset
                header_size, flags = struct.unpack_from('<HH', data, entry)
                value = entry + header_size
                assert flags & 1 == 0 and data[value+3] == 0x1d
                assert struct.unpack_from('<I', data, value+4)[0] == old
                struct.pack_into('<I', data, value+4, new)
                found.add(index)
    assert found == COLORS.keys()
    return bytes(data)
