import os
import sys

sys.path.insert(0, '/workspace/py/pkg')

from freetts_py.voice import Kevin16

data_dir = sys.argv[1]
voice = sys.argv[2]
cases_file = sys.argv[3]
out_dir = sys.argv[4]
wpm = float(sys.argv[5])
pitch = float(sys.argv[6])
prange = float(sys.argv[7])

db = 'cmu_us_kal.bin' if voice == 'kevin' else 'cmu_us_kal16.bin'
v = Kevin16(data_dir, os.path.join(data_dir, db))
v.set_rate(wpm)
v.pitch = pitch
v.pitch_range = prange

os.makedirs(out_dir, exist_ok=True)
cases = [l.rstrip('\n') for l in open(cases_file, encoding='utf-8').read().split('\n')]
cases = [c for c in cases if c]

total = 0
with open(os.path.join(out_dir, 'log.txt'), 'w') as log:
    log.write('sample_rate %d\n' % v.sample_rate)
    for i, line in enumerate(cases):
        buf = bytearray()
        for pcm in v.speak(line):
            buf += pcm.tobytes()
        total += len(buf) // 2
        with open(os.path.join(out_dir, 'case_%03d.pcm' % i), 'wb') as f:
            f.write(buf)
        log.write('case %d bytes %d text %s\n' % (i, len(buf), line))
    log.write('cases %d\n' % len(cases))
    log.write('total_samples %d\n' % total)
print('cases=%d samples=%d' % (len(cases), total))
