import sys, re
from loguru import logger; logger.remove()
from androguard.misc import AnalyzeAPK
a, ds, dx = AnalyzeAPK(sys.argv[1])
pat = re.compile(sys.argv[2])
for d in ds:
    for c in d.get_classes():
        if pat.search(c.get_name()): print(c.get_name())
