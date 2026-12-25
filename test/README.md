# Golden tests: the Java port against the Python original

The point of these tests is that the port must not be a re-interpretation. It must produce the
same samples. The comparison is byte-for-byte, with no tolerance at all.

## What is compared

`golden.py` drives the original pure-Python engine (from the `freeTTS` NVDA add-on, in
`freetts_py/`). `Golden.java` drives the Java port. Both write one raw 16-bit little-endian mono
PCM file per input line, so `cmp.py` can compare them file by file.

```sh
DATA=<the freetts data dir with the .bin and .txt files>

# 51 sentences, four configurations
python3 test/golden.py $DATA kevin16 test/cases.txt /tmp/py16 150 100 11
java -cp <classes> com.freetts.test.Golden $DATA kevin16 test/cases.txt /tmp/jv16 150 100 11
python3 test/cmp.py /tmp/py16 /tmp/jv16 "kevin16 150 100 11"

python3 test/golden.py $DATA kevin     test/cases.txt /tmp/py8  150 100 11
java -cp <classes> com.freetts.test.Golden $DATA kevin     test/cases.txt /tmp/jv8  150 100 11
python3 test/cmp.py /tmp/py8 /tmp/jv8 "kevin 150 100 11"

python3 test/golden.py $DATA kevin16 test/cases.txt /tmp/pyf 260 135 22
java -cp <classes> com.freetts.test.Golden $DATA kevin16 test/cases.txt /tmp/jvf 260 135 22
python3 test/cmp.py /tmp/pyf /tmp/jvf "kevin16 260 135 22"

python3 test/golden.py $DATA kevin     test/cases.txt /tmp/pys 90 85 6
java -cp <classes> com.freetts.test.Golden $DATA kevin     test/cases.txt /tmp/jvs 90 85 6
python3 test/cmp.py /tmp/pys /tmp/jvs "kevin 90 85 6"

# 23 edge cases, both voices
python3 test/golden.py $DATA kevin16 test/edge.txt /tmp/pye 150 100 11
java -cp <classes> com.freetts.test.Golden $DATA kevin16 test/edge.txt /tmp/jve 150 100 11
python3 test/cmp.py /tmp/pye /tmp/jve "edge 16k"
python3 test/golden.py $DATA kevin     test/edge.txt /tmp/pye8 150 100 11
java -cp <classes> com.freetts.test.Golden $DATA kevin     test/edge.txt /tmp/jve8 150 100 11
python3 test/cmp.py /tmp/pye8 /tmp/jve8 "edge 8k"
```

The last argument of `Golden` and `golden.py` is rate in words per minute, base pitch in Hz and
pitch range in Hz. 150 / 100 / 11 is the voice's natural setting.

`cases.txt` covers plain sentences, numbers up to 10^12, money, dates, times, ordinals, fractions,
percentages, phone numbers, dashes, quotes, ellipses, acronyms, dotted forms, email and URL,
Roman numerals, a 300-character run-on sentence that forces the utterance splitter, and a
multi-sentence paragraph.

`edge.txt` covers contractions, `10%`, `3.14159`, `1e10`, `2.5E-3`, `A1B2`, `C++`, `1,2,3`,
`(555) 123-4567`, a URL, `III`/`XIV`/`XIX`/`XL`, `e.g.`/`i.e.`/`vs.`/`9 a.m.`, `U.S.`/`U.K.`,
single letters and digits, `Mr`, hyphenated compounds, `Hello---world!!! Really???`, nested quotes,
`$1`, `$0.99`, chapter and page numbers, fractions, and a negative temperature.

`long.txt` is 5,783 characters and produces 328.8 seconds of audio.

## Streaming

`StreamTest.java` replays the service's streaming path (a producer thread synthesising one
sentence ahead into a bounded queue, a consumer chopping into 4,096-byte callback buffers) and
writes the concatenated result. It must equal the same reference file:

```sh
java -cp <classes> com.freetts.test.StreamTest $DATA test/long.txt /tmp/stream.pcm 4096 4
cmp /tmp/stream.pcm <the Python reference for long.txt>
```

## Result at the time of writing

251 comparisons, 251 byte-for-byte identical, tolerance zero, including every total sample count.
