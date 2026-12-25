import os
import sys

py = sys.argv[1]
jv = sys.argv[2]
names = sorted(f for f in os.listdir(py) if f.endswith('.pcm'))
bad = 0
samples = 0
for n in names:
    a = open(os.path.join(py, n), 'rb').read()
    b = open(os.path.join(jv, n), 'rb').read()
    samples += len(a) // 2
    if a != b:
        bad += 1
print('%s  files %d  samples %d  mismatched %d' % (sys.argv[3], len(names), samples, bad))
