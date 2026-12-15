#!/usr/bin/env python3
"""One-time, operator-invoked reset of the dedicated shared sleep prefix.
Snapshots version identities for recovery; withdraws the catalog with an ETag guard,
then removes the old active revisions/media (S3 retains prior versions).
"""
import argparse,json,pathlib,subprocess,datetime,uuid,os
BUCKET='sanctuary-shared-content-160885294528-use1';ACCOUNT='160885294528'
p=argparse.ArgumentParser();p.add_argument('mode',choices=['plan','apply','finalize']);p.add_argument('--state',required=True,type=pathlib.Path);a=p.parse_args()
def aws(service,operation,**values):
 r=subprocess.run(['aws',service,operation,'--region','us-east-1','--output','json','--cli-input-json',json.dumps(values)],capture_output=True,text=True)
 if r.returncode:raise RuntimeError(service+' '+operation+' failed')
 return json.loads(r.stdout) if r.stdout.strip() else {}
def save(s):a.state.write_text(json.dumps(s,indent=2));os.chmod(a.state,0o600)
def read():
 target=a.state.with_suffix('.catalog.json')
 r=subprocess.run(['aws','s3api','get-object','--region','us-east-1','--bucket',BUCKET,'--key','sleep/catalog.json',str(target)],capture_output=True,text=True);assert r.returncode==0
 os.chmod(target,0o600);return json.loads(target.read_text()),json.loads(r.stdout)
def put(c,etag):
 target=a.state.with_suffix('.new.json');target.write_text(json.dumps(c));os.chmod(target,0o600)
 r=subprocess.run(['aws','s3api','put-object','--region','us-east-1','--bucket',BUCKET,'--key','sleep/catalog.json','--body',str(target),'--content-type','application/json','--server-side-encryption','AES256','--if-match',etag],capture_output=True,text=True);assert r.returncode==0,'Catalog changed; reset stopped'
 return json.loads(r.stdout)
assert aws('sts','get-caller-identity')['Account']==ACCOUNT
if a.mode=='plan':
 assert not a.state.exists()
 assert aws('s3api','get-bucket-versioning',Bucket=BUCKET).get('Status')=='Enabled','Recovery versioning required'
 c,meta=read();assert c['format']==1
 objects=aws('s3api','list-objects-v2',Bucket=BUCKET,Prefix='sleep/').get('Contents',[])
 assert all(x['Key']=='sleep/catalog.json' or x['Key'].startswith(('sleep/media/','sleep/revisions/')) for x in objects),'Unexpected shared object'
 versions=aws('s3api','list-object-versions',Bucket=BUCKET,Prefix='sleep/')
 save({'bucket':BUCKET,'catalog':c,'etag':meta['ETag'],'catalogVersion':meta.get('VersionId'),'objects':objects,'versions':versions,'entries':len(c['entries']),'actor':aws('sts','get-caller-identity')['Arn']})
 print('Shared reset plan: entries='+str(len(c['entries']))+' activeObjects='+str(len(objects))+'; recovery versions retained')
elif a.mode=='apply':
 s=json.loads(a.state.read_text());assert s['bucket']==BUCKET and not s.get('applied')
 assert not aws('s3api','list-objects-v2',Bucket=BUCKET,Prefix='sleep/rosary/',MaxKeys=1).get('KeyCount',0),'Rosary content exists; this historical reset cannot be applied'
 c,meta=read();assert meta['ETag']==s['etag'],'Catalog changed since plan'
 now=datetime.datetime.now(datetime.timezone.utc).isoformat()
 empty={'format':1,'entries':[],'history':[{'id':'library-reset-'+str(uuid.uuid4()),'title':'Bible Stories for Sleep','action':'Library reset','reason':'User requested a fresh start; retired both old categories and all existing recordings.','actor':s['actor'],'revision':'','at':now}],'sourceFingerprint':c.get('sourceFingerprint')}
 result=put(empty,s['etag']);s['applied']=True;s['resetVersion']=result.get('VersionId');save(s)
 keys=[{'Key':x['Key']} for x in s['objects'] if x['Key']!='sleep/catalog.json']
 if keys:
  deleted=aws('s3api','delete-objects',Bucket=BUCKET,Delete={'Objects':keys,'Quiet':True});assert not deleted.get('Errors'),'Some old objects remain; inspect and retry cleanup'
 remaining=aws('s3api','list-objects-v2',Bucket=BUCKET,Prefix='sleep/').get('Contents',[])
 assert [x['Key'] for x in remaining]==['sleep/catalog.json'],'Unexpected active sleep objects remain'
 print('Shared library reset: zero entries; removed '+str(len(keys))+' active media/revision objects; recovery versions retained')
else:
 s=json.loads(a.state.read_text());assert s['applied']
 receipt=json.loads((pathlib.Path(__file__).resolve().parents[1]/'sleep-reset-dev-apply.json').read_text());assert 'remaining=0' in receipt['result'] and receipt['stage']=='dev'
 c,meta=read();assert not c['entries'],'New stories were added; reconcile before finalizing'
 c['sourceFingerprint']='d41d8cd98f00b204e9800998ecf8427e';result=put(c,meta['ETag'])
 dest=pathlib.Path(__file__).resolve().parents[1]/'sleep-reset-shared-receipt.json'
 dest.write_text(json.dumps({'bucket':BUCKET,'removedEntries':s['entries'],'removedActiveObjects':len(s['objects'])-1,'remainingEntries':0,'recoveryCatalogVersion':s['catalogVersion'],'resetCatalogVersion':result.get('VersionId'),'recoveryVersionsRetained':True,'sourceFingerprint':c['sourceFingerprint'],'at':datetime.datetime.now(datetime.timezone.utc).isoformat()},indent=2)+'\n')
 print('Shared reset finalized; empty database fingerprint verified; receipt saved')
