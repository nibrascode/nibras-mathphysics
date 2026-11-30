#!/bin/bash
# Runs JVM unit tests and prints compile errors / failing assertions compactly.
cd "$(dirname "$0")/.."
filter=""
[ -n "$1" ] && filter="--tests $1"
timeout 1500 ./gradlew --no-daemon -q testDebugUnitTest $filter > /tmp/nmp-test.log 2>&1
code=$?
grep -E "^e: " /tmp/nmp-test.log | sed 's#file:///workspace/nibras-mathphysics/app/src/##' | head -40
grep -E "tests completed" /tmp/nmp-test.log
python3 - <<'PY'
import glob, xml.etree.ElementTree as ET
tot=fail=0
for f in glob.glob('app/build/test-results/testDebugUnitTest/*.xml'):
    r=ET.parse(f).getroot()
    tot+=int(r.get('tests'));
    for tc in r.iter('testcase'):
        for fl in list(tc.findall('failure'))+list(tc.findall('error')):
            fail+=1
            msg=(fl.get('message') or '')[:300]
            line=[l for l in (fl.text or '').splitlines() if 'nibrascode' in l][:2]
            print('FAIL', tc.get('classname').split('.')[-1]+'.'+tc.get('name'), '|', msg, '|', ' '.join(x.strip() for x in line))
print(f'TOTAL {tot} FAILED {fail}')
PY
echo "EXIT $code"
