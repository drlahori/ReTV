import sys, re
from loguru import logger; logger.remove()
from androguard.misc import AnalyzeAPK
a, ds, dx = AnalyzeAPK(sys.argv[1])
pat = re.compile(sys.argv[2])
seen = set()
for s in dx.get_strings():
    v = s.get_value()
    if pat.search(v):
        for cls, m in s.get_xref_from():
            key = (m.class_name, m.name)
            if key in seen: continue
            seen.add(key)
            print("STR", repr(v)[:80], "<-", m.class_name, m.name)
