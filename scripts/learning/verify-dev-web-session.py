#!/usr/bin/env python3
"""Check real DEV web-login cookies using only a caller-created disposable fixture.
No token is passed in an Authorization header. A standard browser cookie jar
selects cookies by host/path, so this catches /me-only session scope regressions.
"""
import argparse,datetime,http.cookiejar,json,pathlib,urllib.error,urllib.request
BASE='https://dev-api.mydailysanctuary.com'

def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('--disposable-fixture',type=pathlib.Path,required=True)
    p.add_argument('--output',type=pathlib.Path,required=True)
    a=p.parse_args();fixture=json.loads(a.disposable_fixture.read_text())
    if not fixture['email'].startswith('learning-browser-') or not fixture['email'].endswith('@example.invalid'):raise RuntimeError('Only the explicit disposable DEV browser fixture is allowed')
    jar=http.cookiejar.CookieJar();browser=urllib.request.build_opener(urllib.request.HTTPCookieProcessor(jar))
    report={'environment':'DEV','checkedAtUtc':datetime.datetime.now(datetime.timezone.utc).isoformat(),'authorizationHeadersUsed':False,'checks':[],'passed':False}
    def request(path,method='GET',body=None,expected=200):
        req=urllib.request.Request(BASE+path,data=None if body is None else json.dumps(body).encode(),method=method,headers={'Content-Type':'application/json'})
        try:
            with browser.open(req,timeout=25) as response:status,data=response.status,response.read()
        except urllib.error.HTTPError as error:status,data=error.code,error.read()
        if status!=expected:raise RuntimeError(f'{method} {path.split("?")[0]} returned {status}; expected {expected}')
        return json.loads(data) if data else None
    try:
        request('/auth/web/login','POST',{'email':fixture['email'],'password':fixture['password']})
        identity=[c for c in jar if c.name=='sanctuary_id']
        paths={c.path for c in identity}
        if paths!={'/me','/content/learn'} or any(not c.secure or not c.has_nonstandard_attr('HttpOnly') for c in identity):raise RuntimeError('Identity cookies do not have the expected scoped, Secure/HttpOnly paths')
        report['checks'].append('Normal web login issues Secure/HttpOnly identity cookies scoped to /me and /content/learn')
        request('/me');request('/me/learn/profile')
        library=request('/content/learn/library?audience=family')
        request('/content/learn/daily?audience=family');request('/content/learn/cards?audience=family')
        if not library['items']:raise RuntimeError('Published DEV family library was empty')
        request('/content/learn/lessons/'+library['items'][0]['id'])
        report['checks'].append('Progress, library, daily, cards and lesson endpoints authenticate using browser cookies only')
        request('/auth/web/logout','POST',expected=204)
        if any(c.name in {'sanctuary_id','sanctuary_refresh'} for c in jar):raise RuntimeError('Logout left a web session cookie behind')
        request('/me/learn/profile',expected=401);request('/content/learn/daily?audience=family',expected=401)
        report['checks'].append('Logout removes both identity paths and refresh cookie; progress and learning content then reject guest requests')
        report['passed']=True
    finally:
        a.output.write_text(json.dumps(report,indent=2)+'\n');print(json.dumps(report,indent=2))
if __name__=='__main__':main()
