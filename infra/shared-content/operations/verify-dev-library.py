#!/usr/bin/env python3
"""DEV-only catalog/media verification with a suppressed-email disposable member.
Private credentials stay in a 0600 temporary state file, never receipts or console output.
"""
import argparse,array,hashlib,json,math,os,pathlib,secrets,subprocess,tempfile,urllib.request,urllib.error,uuid,wave,time
REGION='us-east-1';POOL='us-east-1_oCrXzjKbV';CLIENT='2ukk5f1esf1gmgi9aadvvbjjgs';BASE='https://dev-api.mydailysanctuary.com'
ROOT=pathlib.Path(__file__).resolve().parents[3]
p=argparse.ArgumentParser();p.add_argument('mode',choices=['baseline','check','cleanup']);p.add_argument('--state',required=True,type=pathlib.Path);a=p.parse_args()
def aws(service,operation,**data):
 with tempfile.NamedTemporaryFile(mode='w',suffix='.json',prefix='sanctuary-qa-request-',delete=False)as private:
  os.chmod(private.name,0o600);json.dump(data,private);request_path=private.name
 try:r=subprocess.run(['aws',service,operation,'--region',REGION,'--output','json','--cli-input-json','file://'+request_path],capture_output=True,text=True)
 finally:os.unlink(request_path)
 if r.returncode:raise RuntimeError('AWS '+service+' '+operation+' failed; private details suppressed')
 return json.loads(r.stdout) if r.stdout.strip() else {}
def save(data):
 fd=os.open(a.state,os.O_WRONLY|os.O_CREAT|os.O_TRUNC,0o600)
 with os.fdopen(fd,'w')as f:json.dump(data,f)
def request(url,token=None,headers=None):
 h={'User-Agent':'Sanctuary-DEV-shared-content-verification'};h.update(headers or {})
 if token:h['Authorization']='Bearer '+token
 with urllib.request.urlopen(urllib.request.Request(url,headers=h),timeout=120)as r:return r.status,dict(r.headers.items()),r.read()
def get_json(path,token=None):return json.loads(request(BASE+path,token)[2])
def header(headers,name):return next((v for k,v in headers.items()if k.lower()==name.lower()),'')
def denied(url):
 try:request(url)
 except urllib.error.HTTPError as e:return e.code
 raise AssertionError('Anonymous private content was accessible')
def audio_decode(blob):
 with tempfile.TemporaryDirectory(prefix='sanctuary-audio-check-')as directory:
  source=pathlib.Path(directory)/'recording.audio';target=pathlib.Path(directory)/'decoded.wav';source.write_bytes(blob)
  result=subprocess.run(['/usr/bin/afconvert',str(source),str(target),'-f','WAVE','-d','LEI16'],capture_output=True)
  assert result.returncode==0,'Apple audio decoder could not read a recording'
  with wave.open(str(target),'rb')as f:
   rate=f.getframerate();channels=f.getnchannels();duration=f.getnframes()/rate;peak=0;power=0;count=0
   while chunk:=f.readframes(32768):
    values=array.array('h');values.frombytes(chunk)
    if values:peak=max(peak,max(abs(v)for v in values));power+=sum(v*v for v in values);count+=len(values)
  assert duration>0 and peak>0,'Recording decoded as empty or silent'
  return {'seconds':round(duration,2),'sampleRate':rate,'channels':channels,'peak':peak,'rms':round(math.sqrt(power/count),2),'appleDecode':True}
identity=aws('sts','get-caller-identity');assert identity['Account']=='160885294528'
if a.mode=='cleanup':
 state=json.loads(a.state.read_text());assert state['pool']==POOL and state['email'].startswith('shared-library-qa-') and state['email'].endswith('@example.invalid')
 aws('cognito-idp','admin-delete-user',UserPoolId=POOL,Username=state['username']);a.state.with_suffix('.live.json').unlink(missing_ok=True);a.state.unlink();print('Disposable DEV QA member removed; private state deleted');raise SystemExit
if a.mode=='baseline':
 assert not a.state.exists(),'QA state exists'
 email='shared-library-qa-'+uuid.uuid4().hex+'@example.invalid';password=secrets.token_urlsafe(32)+'aA9!'
 user=aws('cognito-idp','admin-create-user',UserPoolId=POOL,Username=email,MessageAction='SUPPRESS',UserAttributes=[{'Name':'email','Value':email},{'Name':'email_verified','Value':'true'}])['User']
 state={'pool':POOL,'email':email,'username':user['Username'],'password':password};save(state)
 aws('cognito-idp','admin-set-user-password',UserPoolId=POOL,Username=state['username'],Password=password,Permanent=True)
else:state=json.loads(a.state.read_text());assert state['pool']==POOL
result=aws('cognito-idp','initiate-auth',ClientId=CLIENT,AuthFlow='USER_PASSWORD_AUTH',AuthParameters={'USERNAME':state['email'],'PASSWORD':state['password']})
token=result['AuthenticationResult']['IdToken']
assert denied(BASE+'/content/sleep-stories?kind=scripture')==401,'Member gate did not reject anonymous access'
assert denied(BASE+'/admin-api/shared-library') in (401,403),'Admin gate did not reject anonymous access'
records=[];media=[];native=[];stable_covers=True
for kind in ['story','scripture']:
 for lang in ['en','es','pl']:
  previews=get_json('/content/sleep-previews?kind='+kind+'&lang='+lang)
  assert all(not row['audioUrl']and not row['transcript']for row in previews),'Preview exposed protected content'
  repeated=get_json('/content/sleep-previews?kind='+kind+'&lang='+lang)
  if a.mode=='check':stable_covers &= [r['imageUrl']for r in previews]==[r['imageUrl']for r in repeated]
  for row in previews:
   detail=get_json('/content/sleep-stories/'+row['slug']+'?lang='+lang,token)
   canonical={k:v for k,v in detail.items()if k not in ['imageUrl','audioUrl','transcript']};canonical['transcriptSha256']=hashlib.sha256(detail['transcript'].encode()).hexdigest();canonical['lang']=lang;records.append(canonical)
   if lang!='en':continue
   native.append(detail)
   status,headers,cover=request(detail['imageUrl']);assert status==200 and header(headers,'Content-Type').startswith('image/')and len(cover)>1000
   entry={'id':detail['id'],'coverSha256':hashlib.sha256(cover).hexdigest(),'availability':detail['availability']}
   if detail['audioUrl']:
    status,headers,blob=request(detail['audioUrl']);assert status==200 and header(headers,'Content-Type').startswith('audio/')and len(blob)>1000
    range_status,range_headers,part=request(detail['audioUrl'],headers={'Range':'bytes=0-2047','Origin':'https://dev.mydailysanctuary.com'})
    assert header(range_headers,'Access-Control-Allow-Origin')=='https://dev.mydailysanctuary.com','Web audio CORS failed'
    assert range_status==206 and part==blob[:2048] and header(range_headers,'Content-Range').startswith('bytes 0-2047/'),'Audio seeking failed'
    assert 'no-store'in header(headers,'Cache-Control'),'Audio cache protection missing'
    entry.update({'audioSha256':hashlib.sha256(blob).hexdigest(),'audioBytes':len(blob),'rangeSupported':True,'decode':audio_decode(blob)})
    if a.mode=='check':
     assert detail['audioUrl'].startswith('https://sanctuary-shared-content-160885294528-use1.s3.'),'Audio did not move to the shared S3 bucket'
     unsigned=detail['audioUrl'].split('?',1)[0];assert denied(unsigned)==403,'S3 audio unexpectedly public'
   media.append(entry)
records.sort(key=lambda x:(x['lang'],x['id']));media.sort(key=lambda x:x['id'])
current={'records':records,'media':media,'anonymousMemberGate':True,'publicPreviewProtected':True,'stableCovers':stable_covers}
if a.mode=='baseline':state['baseline']=current;save(state);print('Captured DEV baseline: '+str(len(media))+' visible entries, '+str(sum('audioSha256'in m for m in media))+' playable recordings')
else:
 assert records==state['baseline']['records'],'Catalog metadata or transcript changed during migration'
 assert media==state['baseline']['media'],'Cover or recording bytes/playback changed during migration'
 assert stable_covers,'Shared cover URLs are not stable'
 fd=os.open(a.state.with_suffix('.live.json'),os.O_WRONLY|os.O_CREAT|os.O_TRUNC,0o600)
 with os.fdopen(fd,'w')as f:json.dump(native,f)
 receipt=dict(current,stage='dev',verifiedAt=time.strftime('%Y-%m-%dT%H:%M:%SZ',time.gmtime()),matchesBeforeCutover=True)
 (ROOT/'infra/shared-content/dev-api-verification.json').write_text(json.dumps(receipt,indent=2)+'\n');print('DEV API verified: unchanged content/media, three languages, protected previews, stable covers, Apple audio decoding, and audio seeking')
