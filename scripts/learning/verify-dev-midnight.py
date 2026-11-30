#!/usr/bin/env python3
"""Observe the next real UTC midnight against the deployed DEV API.
This never changes a server/device clock or installs a clock override. It waits
until just before the real boundary, uses one message-suppressed disposable DEV
member, records pre/post server HTTP dates, then deletes only that fixture.
"""
import argparse, datetime, email.utils, importlib.util, json, pathlib, secrets, subprocess, time, urllib.request, uuid
ROOT=pathlib.Path(__file__).resolve().parents[2]
spec=importlib.util.spec_from_file_location('dev_qa',pathlib.Path(__file__).with_name('verify-dev.py'))
qa=importlib.util.module_from_spec(spec);spec.loader.exec_module(qa)
UTC=datetime.timezone.utc

def next_midnight(now):
    return datetime.datetime.combine(now.astimezone(UTC).date()+datetime.timedelta(days=1),datetime.time(),UTC)

def wait_until(instant):
    while True:
        remaining=(instant-datetime.datetime.now(UTC)).total_seconds()
        if remaining<=0:return
        time.sleep(min(60,remaining))

def daily_request(audience, token):
    request = urllib.request.Request(qa.BASE+'/content/learn/daily?audience='+audience,
        headers={'Authorization':'Bearer '+token})
    with urllib.request.urlopen(request, timeout=25) as response:
        server_date = response.headers.get('Date')
        if not server_date: raise RuntimeError('Missing server HTTP Date; no real boundary pass claimed')
        return json.loads(response.read()), email.utils.parsedate_to_datetime(server_date)

def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('--observe-real-midnight',action='store_true',required=True)
    p.add_argument('--output',type=pathlib.Path,required=True)
    p.add_argument('--start-dev-if-unavailable',action='store_true',help='Use the existing DEV start workflow 45 minutes before the check if normal nightly suspension left the API unavailable')
    a=p.parse_args()
    identity=subprocess.run(['aws','sts','get-caller-identity','--output','json'],capture_output=True,text=True,check=True,timeout=30)
    if json.loads(identity.stdout)['Account']!='160885294528':raise RuntimeError('Unexpected AWS account')
    target=next_midnight(datetime.datetime.now(UTC))
    report={'environment':'DEV','status':'waiting_for_real_utc_boundary','targetUtc':target.isoformat(),'clockOverridesUsed':False,'step5Started':False,'observations':[],'fixtureCreated':False,'cleanup':None}
    def save():
        a.output.parent.mkdir(parents=True,exist_ok=True)
        temporary=a.output.with_suffix(a.output.suffix+'.tmp')
        temporary.write_text(json.dumps(report,indent=2)+'\n');temporary.replace(a.output)
    save();print(json.dumps({'status':report['status'],'targetUtc':report['targetUtc']}),flush=True)
    if a.start_dev_if_unavailable:
        wait_until(target-datetime.timedelta(minutes=45))
        try:qa.request('/health')
        except Exception:
            subprocess.run(['gh','workflow','run','dev-environment-control.yml','--ref','codex/learning-recovery-and-dev-readiness','-f','action=start'],check=True,capture_output=True,text=True,timeout=30)
            report['devStartRequestedAtUtc']=datetime.datetime.now(UTC).isoformat();save()
            while datetime.datetime.now(UTC)<target-datetime.timedelta(minutes=2):
                try:qa.request('/health');break
                except Exception:time.sleep(30)
            else:raise RuntimeError('DEV did not become healthy before the real midnight observation window')
    wait_until(target-datetime.timedelta(seconds=40))
    username=None;token=None
    try:
        qa.request('/health')
        email='learning-midnight-'+uuid.uuid4().hex+'@example.invalid'
        password=secrets.token_urlsafe(32)+'aA7!'
        username=qa.aws('admin-create-user',{'UserPoolId':qa.POOL,'Username':email,'MessageAction':'SUPPRESS','UserAttributes':[{'Name':'email','Value':email},{'Name':'email_verified','Value':'true'}]})['User']['Username']
        report['fixtureCreated']=True;save()
        qa.aws('admin-set-user-password',{'UserPoolId':qa.POOL,'Username':username,'Password':password,'Permanent':True})
        token=qa.request('/auth/login',method='POST',body={'email':email,'password':password})['idToken']
        qa.request('/me',token)
        previous={};old_date=(target-datetime.timedelta(days=1)).date().isoformat()
        for audience in ['family','explore','deepen']:
            daily,server_date=daily_request(audience,token)
            if server_date>=target:raise RuntimeError('Server pre-boundary response arrived after midnight')
            if daily['day']!=old_date or len(daily['questions'])!=5:raise RuntimeError('Pre-midnight daily set unavailable or wrong date: '+audience)
            if datetime.datetime.fromisoformat(daily['resetsAt'].replace('Z','+00:00'))!=target:raise RuntimeError('Pre-midnight reset timestamp differs: '+audience)
            body={'requestId':str(uuid.uuid4()),'lessonId':None,'daily':True,'audience':audience}
            run=qa.request('/me/learn/runs',token,'POST',body)
            alias={**body,'requestId':str(uuid.uuid4())}
            if qa.request('/me/learn/runs',token,'POST',alias)['id']!=run['id']:raise RuntimeError('Pre-midnight run did not resume')
            prompt=run['questions'][0]
            answered=qa.request('/me/learn/runs/'+run['id']+'/answers/'+prompt['id'],token,'POST',{'selected':0})
            previous[audience]={'daily':daily,'run':answered,'body':body,'alias':alias,'serverHttpDate':server_date.isoformat()}
        observed=datetime.datetime.now(UTC)
        if observed>=target:raise RuntimeError('Pre-midnight window missed; no rollover pass claimed')
        report['observations'].append({'phase':'before','observedAtUtc':observed.isoformat(),'day':old_date,'paths':3,'unfinishedDailyRuns':3,'serverHttpDates':{a:p['serverHttpDate'] for a,p in previous.items()}})
        report['status']='before_boundary_verified';save();print(json.dumps(report['observations'][-1]),flush=True)
        wait_until(target+datetime.timedelta(seconds=2))
        other=qa.request('/auth/login',method='POST',body={'email':email,'password':password})['idToken']
        after_dates={}
        for audience,prior in previous.items():
            daily,server_date=daily_request(audience,other)
            if server_date<target:raise RuntimeError('Server post-boundary response has not crossed midnight')
            after_dates[audience]=server_date.isoformat()
            if daily['day']!=target.date().isoformat() or len(daily['questions'])!=5:raise RuntimeError('Post-midnight daily did not advance: '+audience)
            if daily['questions']==prior['daily']['questions']:raise RuntimeError('The curated next-day questions did not change: '+audience)
            if datetime.datetime.fromisoformat(daily['resetsAt'].replace('Z','+00:00'))!=target+datetime.timedelta(days=1):raise RuntimeError('Next reset timestamp did not advance')
            old=prior['run'];base='/me/learn/runs/'+old['id']
            qa.request(base+'/answers/'+old['questions'][1]['id'],other,'POST',{'selected':0},expected=409)
            replay=qa.request(base+'/answers/'+old['questions'][0]['id'],other,'POST',{'selected':1})
            if replay['answers']!=old['answers']:raise RuntimeError('Saved answer changed after rollover')
            if qa.request('/me/learn/runs',other,'POST',prior['alias'])['id']!=old['id']:raise RuntimeError('Saved start-request identity changed across midnight')
            new_body={'requestId':str(uuid.uuid4()),'lessonId':None,'daily':True,'audience':audience}
            new=qa.request('/me/learn/runs',other,'POST',new_body)
            if new['id']==old['id'] or new['day']!=daily['day']:raise RuntimeError('New date did not create a new daily run')
            if qa.request('/me/learn/runs',token,'POST',{**new_body,'requestId':str(uuid.uuid4())})['id']!=new['id']:raise RuntimeError('New daily run differs across sessions')
        report['observations'].append({'phase':'after','observedAtUtc':datetime.datetime.now(UTC).isoformat(),'day':target.date().isoformat(),'paths':3,'nextDayQuestionsChanged':True,'oldUnansweredQuestionsRejected':True,'oldSavedAnswersPreserved':True,'startRequestAliasesPreserved':True,'newDailyRunsDistinctAndSharedAcrossSessions':True,'serverHttpDates':after_dates})
        report['status']='passed';save();print(json.dumps(report['observations'][-1]),flush=True)
    except Exception as error:
        report['status']='failed';report['failure']=str(error);save();raise
    finally:
        clean=True
        if username:
            try:
                if token:qa.request('/me',token,'DELETE',expected=204)
                else:qa.aws('admin-delete-user',{'UserPoolId':qa.POOL,'Username':username})
            except Exception:
                # Fallback is scoped to the one username created above, never an existing member.
                try:qa.aws('admin-delete-user',{'UserPoolId':qa.POOL,'Username':username})
                except Exception:clean=False
                # A missing API cascade still needs investigation; do not claim a complete cleanup.
                report['apiCleanupVerified']=False
                clean=False
        report['cleanup']=clean;save();print(json.dumps({'status':report['status'],'cleanup':clean}),flush=True)
        if not clean:raise RuntimeError('Disposable midnight fixture cleanup needs attention')

if __name__=='__main__':main()
