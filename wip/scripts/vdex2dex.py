import sys, struct, os
for p in sys.argv[1:]:
    b = open(p, 'rb').read()
    i = 0; n = 0
    while True:
        i = b.find(b'dex\n0', i)
        if i < 0: break
        size = struct.unpack_from('<I', b, i + 32)[0]
        out = p.replace('.vdex', f'_{n}.dex'); open(out, 'wb').write(b[i:i+size]); print(out, size)
        i += size; n += 1
