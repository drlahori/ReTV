import sys
from loguru import logger; logger.remove()
from androguard.misc import AnalyzeAPK
a, ds, dx = AnalyzeAPK(sys.argv[1])
want = sys.argv[2:]
for d in ds:
    for c in d.get_classes():
        if c.get_name() in [w.split('->')[0] for w in want]:
            for m in c.get_methods():
                for w in want:
                    cn, _, mn = w.partition('->')
                    if c.get_name() == cn and (not mn or m.get_name() == mn):
                        print("=====", cn, m.get_name(), m.get_descriptor())
                        try: print(m.source())
                        except Exception as e:
                            print("source failed", e)
                            for ins in m.get_instructions(): print("  ", ins.get_name(), ins.get_output())
