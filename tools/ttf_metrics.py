import struct, sys, glob, os

def metrics(path):
    try:
        with open(path, "rb") as f:
            data = f.read()
        if data[:4] not in (b"\x00\x01\x00\x00", b"true", b"ttcf", b"OTTO"):
            return None
        num = struct.unpack(">H", data[4:6])[0]
        tables = {}
        for i in range(num):
            off = 12 + i * 16
            tag = data[off:off+4].decode("latin1")
            o, l = struct.unpack(">II", data[off+8:off+16])
            tables[tag] = (o, l)
        upem = 1000
        if "head" in tables:
            upem = struct.unpack(">H", data[tables["head"][0]+18:tables["head"][0]+20])[0]
        asc = desc = None
        if "hhea" in tables:
            o = tables["hhea"][0]
            asc, desc = struct.unpack(">hh", data[o+4:o+8])
        return upem, asc, desc, (asc - desc) / upem if asc is not None else None
    except Exception as e:
        return "ERR " + str(e)

for p in sorted(glob.glob(sys.argv[1] + "/*.ttf")) + sorted(glob.glob(sys.argv[1] + "/*.otf")):
    m = metrics(p)
    if isinstance(m, tuple):
        print(f"{os.path.basename(p):26} upem={m[0]:6} asc={m[1]:6} desc={m[2]:6} (asc-desc)/upem={m[3]:.4f}")
