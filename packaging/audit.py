"""Offline cross-check of source package versions against a Debian tracker snapshot."""
import sys,json,collections,subprocess
from pathlib import Path
src={}
for line in Path(sys.argv[1]).read_text().splitlines():
    name,v,s,sv=line.split('\t')
    src[s]=sv
db=json.loads(Path(sys.argv[2]).read_bytes())
counts=collections.Counter()
print('source\tversion\tissue\tstatus\turgency\tnote')
for pkg,version in sorted(src.items()):
    for issue,item in sorted(db.get(pkg,{}).items()):
        entry=item.get('releases',{}).get('trixie')
        if not entry or not issue.startswith('CVE-'):continue
        status=entry.get('status','unknown')
        if status=='resolved':
            fixed=entry.get('fixed_version','0')
            if subprocess.call(['dpkg','--compare-versions',version,'ge',fixed])==0:continue
            status='upgrade'
        urgency=entry.get('urgency','unknown')
        counts[status,urgency]+=1
        print(pkg,version,issue,status,urgency,entry.get('nodsa','').replace('\n',' '),sep='\t')
print(len(src),counts,file=sys.stderr)
