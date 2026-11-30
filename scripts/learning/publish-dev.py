#!/usr/bin/env python3
"""Preview or publish the exact source-checked initial curriculum through DEV admin.
Requires an existing MFA-authenticated owner session in SANCTUARY_ADMIN_TOKEN.
Does not create sessions, bypass MFA, modify production, or replace daily sets.
"""
import argparse, datetime, hashlib, json, os, pathlib, urllib.error, urllib.request
ROOT = pathlib.Path(__file__).resolve().parents[2]
BASE = 'https://dev-api.mydailysanctuary.com/admin-api/learning'

def curriculum():
    lessons=json.loads((ROOT/'content/learning/initial-curriculum.en.json').read_text())
    review=json.loads((ROOT/'content/learning/initial-curriculum-review.json').read_text())
    expected={entry['slug']:entry['sha256'] for entry in review['lessons']}
    if len(lessons)!=6 or len(expected)!=6: raise ValueError('Expected the six-lesson initial curriculum')
    for lesson in lessons:
        digest=hashlib.sha256(json.dumps(lesson,ensure_ascii=False,sort_keys=True).encode()).hexdigest()
        if expected.get(lesson['slug'])!=digest: raise ValueError('Content changed since source verification: '+lesson['slug'])
    return lessons

def daily_selection(lessons, offset):
    # Deliberate reuse from ten reviewed exercises per path, not invented unique content.
    questions=[(lesson['slug'],q['key']) for lesson in sorted(lessons,key=lambda l:l['position']) for q in lesson['questions']]
    return [questions[(offset*3+i)%len(questions)] for i in range(5)]

def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('--start',type=datetime.date.fromisoformat,required=True)
    p.add_argument('--days',type=int,default=7)
    p.add_argument('--apply',action='store_true')
    p.add_argument('--reason')
    args=p.parse_args()
    lessons=curriculum()
    if not 1<=args.days<=7: p.error('Initial coverage is bounded to 1–7 days')
    today=datetime.datetime.now(datetime.timezone.utc).date()
    if args.start<today or args.start+datetime.timedelta(days=args.days-1)>today+datetime.timedelta(days=730): p.error('Dates must fall within the API scheduling window')
    plan=[{'day':str(args.start+datetime.timedelta(days=day)),'audience':audience,'questions':daily_selection([l for l in lessons if l['audience']==audience],day)} for day in range(args.days) for audience in ['family','explore','deepen']]
    if not args.apply:
        print(json.dumps({'environment':'DEV','lessons':6,'exercises':30,'scheduledSets':len(plan),'reusesReviewedQuestions':True,'publicationRequiresExistingOwnerMfaSession':True,'plan':plan},indent=2))
        return
    token=os.environ.get('SANCTUARY_ADMIN_TOKEN','')
    if not token: p.error('Sign in through normal owner MFA; supply that existing session as SANCTUARY_ADMIN_TOKEN. No writes made.')
    if not args.reason or len(args.reason.strip())<3: p.error('--reason must identify the review/publication decision')
    def api(path='',method='GET',body=None):
        req=urllib.request.Request(BASE+path,data=None if body is None else json.dumps(body).encode(),method=method,headers={'Content-Type':'application/json','Authorization':'Bearer '+token,'X-Sanctuary-Admin':'1'})
        try:
            with urllib.request.urlopen(req,timeout=30) as response:
                data=response.read();return json.loads(data) if data else None
        except urllib.error.HTTPError as error:
            raise RuntimeError(f'DEV admin {method} {path.split("?")[0]} returned {error.code}; stopped without bypassing authentication') from None
    rows=[]
    for page in range(10001):
        batch=api('/lessons?page='+str(page));rows+=batch
        if len(batch)<30:break
    else: raise RuntimeError('Admin pagination exceeded bound')
    # Preflight every lesson and existing daily set before the first write.
    chosen={}
    for lesson in lessons:
        matching=[r for r in rows if r['lesson']['slug']==lesson['slug'] and r['state'] in ['draft','published']]
        published=next((r for r in matching if r['state']=='published'),None)
        row=published or next((r for r in matching if r['state']=='draft'),None)
        if row and row['lesson']!=lesson: raise RuntimeError('Existing content differs; resolve explicitly in admin: '+lesson['slug'])
        chosen[lesson['slug']]=row
    existing={(r['day'],r['audience']):r for r in api('/daily')}
    # Resolve existing schedule conflicts before publishing any lesson.
    known_ids={(slug,q['key']):identifier for slug,row in chosen.items() if row and row['state']=='published' for q,identifier in zip(row['lesson']['questions'],row['questionIds'])}
    for entry in plan:
        prior=existing.get((entry['day'],entry['audience']))
        if prior and (any(tuple(key) not in known_ids for key in entry['questions']) or prior['questionIds']!=[known_ids[tuple(key)] for key in entry['questions']]):
            raise RuntimeError('Existing daily set differs or cannot be verified; resolve in admin before publication: '+entry['day']+' '+entry['audience'])
    # Existing sets are immutable; reruns only accept a schedule with the exact IDs.
    for lesson in lessons:
        row=chosen[lesson['slug']]
        if row is None: row=api('/lessons','POST',{'lesson':lesson,'expectedVersion':0,'reason':args.reason})
        if row['state']=='draft': row=api('/lessons/'+row['id']+'/publish','POST',{'expectedVersion':row['editVersion'],'reviewed':True,'reason':args.reason})
        chosen[lesson['slug']]=row
    ids={(slug,q['key']):identifier for slug,row in chosen.items() for q,identifier in zip(row['lesson']['questions'],row['questionIds'])}
    for entry in plan:
        question_ids=[ids[tuple(key)] for key in entry['questions']]
        prior=existing.get((entry['day'],entry['audience']))
        if prior:
            if prior['questionIds']!=question_ids: raise RuntimeError('Existing daily set differs; no replacement attempted: '+entry['day']+' '+entry['audience'])
            continue
        api('/daily','POST',{'day':entry['day'],'audience':entry['audience'],'questionIds':question_ids,'reason':args.reason})
    actual={(r['day'],r['audience']):r['questionIds'] for r in api('/daily')}
    for entry in plan:
        if actual.get((entry['day'],entry['audience']))!=[ids[tuple(key)] for key in entry['questions']]: raise RuntimeError('Schedule verification failed')
    print(json.dumps({'environment':'DEV','publishedLessons':6,'verifiedDailySets':len(plan),'reusesReviewedQuestions':True,'ownerIdentityRecordedByAdminApi':True},indent=2))

if __name__=='__main__': main()
