#!/usr/bin/env python3
"""Exercise only disposable DEV members using normal API password authentication.
No mail is sent. No existing member is modified. Credentials/tokens stay in memory
or mode-0600 temporary AWS input files and are never included in the report.
"""
import argparse, datetime, json, pathlib, secrets, subprocess, tempfile, urllib.error, urllib.request, uuid

BASE = 'https://dev-api.mydailysanctuary.com'
POOL = 'us-east-1_oCrXzjKbV'

def aws(operation, payload=None):
    command = ['aws', 'cognito-idp', operation, '--region', 'us-east-1', '--output', 'json']
    with tempfile.TemporaryDirectory(prefix='sanctuary-learning-qa-') as directory:
        if payload is not None:
            path = pathlib.Path(directory) / 'input.json'
            path.write_text(json.dumps(payload)); path.chmod(0o600)
            command += ['--cli-input-json', 'file://' + str(path)]
        result = subprocess.run(command, capture_output=True, text=True)
    if result.returncode:
        raise RuntimeError('DEV fixture operation failed: ' + operation)
    return json.loads(result.stdout or '{}')

def request(path, token=None, method='GET', body=None, expected=200, admin=False):
    headers = {'Content-Type': 'application/json'}
    if token: headers['Authorization'] = 'Bearer ' + token
    if admin: headers['X-Sanctuary-Admin'] = '1'
    req = urllib.request.Request(BASE + path, data=None if body is None else json.dumps(body).encode(), headers=headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=25) as response:
            status, data = response.status, response.read()
    except urllib.error.HTTPError as error:
        status, data = error.code, error.read()
    if status != expected:
        raise RuntimeError(f'{method} {path.split("?")[0]} returned {status}; expected {expected}')
    return json.loads(data) if data else None

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--create-test-accounts', action='store_true', required=True)
    parser.add_argument('--output', type=pathlib.Path, required=True)
    parser.add_argument('--hold-for-admin', action='store_true', help='Keep only the disposable fixtures until Enter so their reports can be inspected in admin')
    args = parser.parse_args()
    identity = subprocess.run(['aws', 'sts', 'get-caller-identity', '--output', 'json'],capture_output=True,text=True,check=True)
    if json.loads(identity.stdout)['Account'] != '160885294528': raise RuntimeError('Unexpected AWS account')
    report = {'environment':'DEV','api':BASE,'checkedAt':datetime.datetime.now(datetime.timezone.utc).isoformat(),'checks':[], 'blocked':[], 'cleanup':False}
    created = []
    try:
        request('/health'); report['checks'].append('API health HTTP 200')
        request('/me/learn/profile', expected=401)
        request('/content/learn/library?audience=family', expected=401)
        report['checks'].append('Guest content/progress denied')
        sessions = []
        for _ in range(2):
            email = 'learning-qa-' + uuid.uuid4().hex + '@example.invalid'
            password = secrets.token_urlsafe(32) + 'aA7!'
            user = aws('admin-create-user', {'UserPoolId':POOL,'Username':email,'MessageAction':'SUPPRESS','UserAttributes':[{'Name':'email','Value':email},{'Name':'email_verified','Value':'true'}]})['User']['Username']
            created.append({'username':user,'token':None})
            aws('admin-set-user-password', {'UserPoolId':POOL,'Username':user,'Password':password,'Permanent':True})
            login = request('/auth/login', method='POST', body={'email':email,'password':password})
            created[-1]['token'] = login['idToken']
            request('/me', login['idToken'])
            sessions.append((email, password, login['idToken']))
        first, second = sessions[0][2], sessions[1][2]
        request('/me/learn/profile', first, 'PUT', {'audience':'family','level':1})
        request('/me/learn/profile', second, 'PUT', {'audience':'deepen','level':2})
        assert request('/me/learn/profile', first)['audience'] == 'family'
        assert request('/me/learn/profile', second)['audience'] == 'deepen'
        another = request('/auth/login', method='POST', body={'email':sessions[0][0],'password':sessions[0][1]})['idToken']
        assert request('/me/learn/profile', another)['audience'] == 'family'
        report['checks'] += ['Two real member password sign-ins','Profile isolation across accounts','Profile persisted across independent sign-ins']
        request('/admin-api/learning/progress/overview', first, expected=401, admin=True)
        report['checks'].append('Ordinary member denied admin reports')
        for audience in ['family','explore','deepen']:
            library = request('/me/learn/library?audience='+audience, first)
            daily = request('/content/learn/daily?audience='+audience, first)
            if not library['items']:
                report['blocked'].append(audience + ': no published lessons; reading/practice/resume unavailable')
                continue
            lesson = request('/content/learn/lessons/'+library['items'][0]['id'], first)
            steps = max(1,len(__import__('re').split(r'\n\s*\n',lesson['reading'].strip())))
            end = request('/me/learn/reading',first,'POST',{'lessonId':lesson['id'],'step':steps-1})
            earlier = request('/me/learn/reading',another,'POST',{'lessonId':lesson['id'],'step':0})
            assert earlier['highestStep'] == end['highestStep']
            body={'requestId':str(uuid.uuid4()),'lessonId':lesson['id'],'daily':False,'audience':audience}
            run=request('/me/learn/runs',first,'POST',body)
            resumed_body={**body,'requestId':str(uuid.uuid4())}
            assert request('/me/learn/runs',another,'POST',resumed_body)['id']==run['id']
            request('/me/learn/runs/'+run['id'],second,expected=404)
            for prompt in run['questions']:
                path='/me/learn/runs/'+run['id']+'/answers/'+prompt['id']
                saved=request(path,first,'POST',{'selected':0})
                retried=request(path,another,'POST',{'selected':1})
                assert saved['answers']==retried['answers']
            assert request('/me/learn/runs/'+run['id'],another)['completed']
            assert request('/me/learn/runs',another,'POST',body)['id']==run['id']
            assert request('/me/learn/runs',another,'POST',resumed_body)['id']==run['id']
            review_body={'eventId':str(uuid.uuid4()),'questionId':run['questions'][0]['id'],'remembered':True}
            assert request('/me/learn/review',first,'POST',review_body)==request('/me/learn/review',another,'POST',review_body)
            report['checks'].append(audience+': monotonic reading, grading, completion, cross-session resume, start/answer/review idempotency and run isolation')
            if len(daily['questions']) != 5:
                report['blocked'].append(audience+': no curated daily set for current UTC date')
            else:
                daily_body={'requestId':str(uuid.uuid4()),'lessonId':None,'daily':True,'audience':audience}
                run=request('/me/learn/runs',first,'POST',daily_body)
                repeat=request('/me/learn/runs',another,'POST',{**daily_body,'requestId':str(uuid.uuid4())})
                assert run['id']==repeat['id']
                report['checks'].append(audience+': daily run shared across independent sign-ins')
        if args.hold_for_admin:
            print(json.dumps({'disposableFixtureSearch':'learning-qa-','checks':report['checks'],'blocked':report['blocked']}),flush=True)
            input('Disposable DEV fixtures ready for admin inspection. Press Enter to clean them up: ')
    finally:
        clean = True
        for item in created:
            try:
                if item['token']: request('/me', item['token'], 'DELETE', expected=204)
                else: aws('admin-delete-user', {'UserPoolId':POOL,'Username':item['username']})
            except Exception:
                clean = False
        report['cleanup']=clean
        args.output.parent.mkdir(parents=True,exist_ok=True)
        args.output.write_text(json.dumps(report,indent=2)+'\n')
        print(json.dumps(report,indent=2))
        if not clean: raise RuntimeError('Disposable DEV account cleanup needs attention')
    return 2 if report['blocked'] else 0

if __name__=='__main__':
    raise SystemExit(main())
