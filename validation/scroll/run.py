"""Exercise direct scroll gestures on an already unlocked device with the scroll-capable CHO installed."""
import argparse
import json
import os
import subprocess
import sys
import time
from pathlib import Path

from fixture import PACKAGE,ROOT,build_fixture
sys.path.insert(0,str(ROOT/'tools'))
import device as d
from verify_lsp_unlock import status

def start(mode):
    d.sh('am','start','-S','-W','-n',PACKAGE+'/.ScrollActivity','--es','mode',mode)
    time.sleep(.9 if mode=='web' else .35)
    current=d.sh('dumpsys','window','windows')
    if not any('mCurrentFocus=' in line and PACKAGE in line for line in current.splitlines()):
        current=d.sh('dumpsys','window')
        assert any('mCurrentFocus=' in line and PACKAGE in line for line in current.splitlines()),'Fixture is covered by another window'

def read_state():
    dump=d.sh('dumpsys','activity',PACKAGE+'/.ScrollActivity','--scroll-state')
    line=next(l for l in dump.splitlines() if 'SCROLL_FIXTURE ' in l)
    return json.loads(line.split('SCROLL_FIXTURE ',1)[1])

def verify_active(output):
    w,h=d.current_display_size()
    base=status()
    assert base.get('scroll_available') and base.get('active')
    rows=[]
    def swipe(down,y=None):
        y=h//2 if y is None else y
        x=w-6 if down else 6
        end=w-218 if down else 218
        before=read_state()
        d.sh('input','swipe',str(x),str(y),str(end),str(y),'185')
        time.sleep(.5)
        after=read_state()
        assert after['wheels']==before['wheels']+1 and after['units']==(-3 if down else 3),(before,after)
        assert abs(after['x']-end)<5 and abs(after['y']-y)<5 and after['clicks']==0,after
        return after
    def record(case,state):
        rows.append(dict(case=case,state=state))
        output.write_text(json.dumps(rows,indent=2),encoding='utf8')
        print('PASS',case,flush=True)
    for mode in ('list','web'):
        start(mode)
        assert swipe(False)[mode]==0
        forward=swipe(True)
        assert forward[mode]>0
        record(mode+'-down',forward)
        reverse=swipe(False)
        assert reverse[mode]<forward[mode]
        record(mode+'-up',reverse)
        # ListView limits one wheel event to roughly one viewport even for a very large axis value.
        bottom=reverse
        for _ in range(40):
            d.sh('input','mouse','scroll',str(w//2),str(h//2),'--axis','VSCROLL,-1000')
            time.sleep(.25)
            sample=read_state()
            if sample[mode]==bottom[mode] and sample[mode]>0:break
            bottom=sample
        else:raise AssertionError("Could not reach bottom: "+mode)
        edge=swipe(True)
        assert edge[mode]==bottom[mode] and edge[mode]>0,(bottom,edge)
        assert swipe(False)[mode]<edge[mode]
        record(mode+'-bottom-and-reverse',edge)
    start('nested')
    d.sh('input','mouse','scroll','218',str(h//2),'--axis','VSCROLL,-3')
    time.sleep(.3)
    initial=read_state();assert initial['left']>0 and initial['right']==initial['outer']==0,initial
    right=swipe(True)
    assert right['right']>0 and right['left']==initial['left'] and right['outer']==0,right
    left=swipe(False)
    assert left['left']<right['left'] and left['right']==right['right'] and left['outer']==0,left
    record('nested-left-and-right',left)
    outside=swipe(True,round(h*.85))
    assert outside['outer']>0 and outside['left']==left['left'] and outside['right']==left['right'],outside
    record('outer-content',outside)
    start('static');swipe(True);still=swipe(False)
    assert still['clicks']==0
    record('static-button',still)
    end=status();assert end['active'] and end['session_starts']==base['session_starts'] and not end.get('error')
    record('session-remains-active',{k:end.get(k) for k in ['active','session_starts','actions','rejected_actions','error']})

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output",type=Path,help="Write results to a new JSON file")
    output=parser.parse_args().output
    if output.exists():raise FileExistsError(output)
    output.parent.mkdir(parents=True,exist_ok=True)
    assert status().get('active') and status().get('scroll_available')
    assert not d.sh('pm','list','packages',PACKAGE).strip()
    os.environ['CHO_TEST_READ_RELEASE_PREFS']='1'
    subprocess.run(d.A+['install','--no-incremental',str(build_fixture())],check=True)
    try:
        with d.preserved_action('right'),d.preserved_action('left'):
            d.choose_action('向下滚动','right');d.choose_action('向上滚动','left')
            verify_active(output)
    finally:
        subprocess.run(d.A+['uninstall',PACKAGE],check=True)

if __name__=='__main__':main()
